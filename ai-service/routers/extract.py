"""知识抽取接口：Java 后端调用，负责文档解析 + LLM 抽取"""
import os
import shutil
import tempfile
from typing import Optional

from fastapi import APIRouter, File, Form, UploadFile
from pydantic import BaseModel

from services.parser import parse_file
from services import llm

router = APIRouter()


class ExtractRequest(BaseModel):
    doc_id: int
    doc_type: Optional[str] = "A"
    file_path: Optional[str] = None
    text: Optional[str] = None


def extract_text(doc_id: int, doc_type: Optional[str], text: Optional[str]):
    """统一执行文本校验和知识抽取，供 JSON 与文件上传两种入口复用。"""
    if not text or not text.strip():
        return {"ok": False, "error": "未提取到文本，请检查文件内容或格式"}

    # LLM 信息抽取（按文档类型出 Schema；无 Key 自动降级规则抽取）
    result = llm.extract_knowledge(text, doc_type or "A")
    result["doc_id"] = doc_id
    result["ok"] = True
    result["engine"] = result.get("engine") or llm.PROVIDER
    return result


@router.post("/api/extract")
def extract(req: ExtractRequest):
    # 兼容同机部署：优先使用 Java 传来的文本，否则尝试读取共享路径。
    text = req.text or parse_file(req.file_path)
    return extract_text(req.doc_id, req.doc_type, text)


@router.post("/api/extract/file")
def extract_uploaded_file(
    doc_id: int = Form(...),
    doc_type: Optional[str] = Form("A"),
    file: UploadFile = File(...),
):
    """分容器部署入口：直接接收 Java 上传的文件，不共享后端本地文件路径。"""
    suffix = os.path.splitext(file.filename or "")[1].lower()
    temp_path = None
    try:
        with tempfile.NamedTemporaryFile(delete=False, suffix=suffix) as temp:
            temp_path = temp.name
            shutil.copyfileobj(file.file, temp)
        return extract_text(doc_id, doc_type, parse_file(temp_path))
    finally:
        file.file.close()
        if temp_path and os.path.exists(temp_path):
            os.remove(temp_path)
