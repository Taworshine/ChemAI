"""统一题库 AI 出题：只生成草稿数据，由教师审核后发布。"""
import json
import re
from typing import Literal

from fastapi import APIRouter
from pydantic import BaseModel, Field

from services import llm

router = APIRouter()


class QuestionGenerateRequest(BaseModel):
    mode: Literal["NORMAL", "COMPOSITE", "LINKED", "QUICK"]
    subject: str = Field(min_length=1, max_length=20)
    concept_name: str = Field(alias="conceptName", min_length=1, max_length=200)
    difficulty: Literal["易", "中", "难"] = "中"
    count: int = Field(default=1, ge=1, le=5)
    requirement: str = Field(default="", max_length=1000)

    model_config = {"populate_by_name": True}


def _answer(value) -> dict:
    if not isinstance(value, dict):
        value = {"referenceAnswer": str(value or "")}
    reference = str(value.get("referenceAnswer") or value.get("answer") or "").strip()
    accepted = value.get("accepted") if isinstance(value.get("accepted"), list) else []
    required = value.get("required") if isinstance(value.get("required"), list) else []
    hints = value.get("hints") if isinstance(value.get("hints"), list) else []
    return {
        "referenceAnswer": reference,
        "accepted": [str(x).strip() for x in accepted if str(x).strip()],
        "required": required,
        "hints": [str(x).strip() for x in hints if str(x).strip()],
        "quickSolution": str(value.get("quickSolution") or reference).strip(),
    }


def _normalize(item: dict, mode: str, req: QuestionGenerateRequest) -> dict:
    base = {
        "conceptName": str(item.get("conceptName") or req.concept_name).strip(),
        "difficulty": item.get("difficulty") if item.get("difficulty") in ("易", "中", "难") else req.difficulty,
    }
    if mode == "NORMAL":
        return {**base, "content": str(item.get("content") or item.get("title") or "").strip(),
                "answer": str(item.get("answer") or item.get("referenceAnswer") or "").strip()}

    content = {
        "schemaVersion": 1,
        "title": str(item.get("title") or "").strip(),
        "material": str(item.get("material") or "").strip(),
        "estimatedMinutes": item.get("estimatedMinutes") if isinstance(item.get("estimatedMinutes"), int) else 10,
    }
    if mode == "QUICK":
        return {**base, "content": content, "answer": _answer(item.get("answer"))}

    collection = "blanks" if mode == "LINKED" else "questions"
    source = item.get(collection) if isinstance(item.get(collection), list) else []
    clean_items = []
    answers = {}
    for index, value in enumerate(source):
        if not isinstance(value, dict):
            continue
        item_id = str(value.get("id") or f"q{index + 1}").strip()
        text_key = "label" if mode == "LINKED" else "title"
        clean_items.append({
            "id": item_id,
            text_key: str(value.get(text_key) or value.get("title") or "").strip(),
            "relation": str(value.get("relation") or "").strip(),
        })
        answers[item_id] = _answer(value.get("answer") or value)
    content[collection] = clean_items
    return {**base, "content": content, "answer": answers}


@router.post("/api/question-generate")
def question_generate(req: QuestionGenerateRequest):
    schemas = {
        "NORMAL": '{"items":[{"content":"单题题干","answer":"标准答案","conceptName":"知识点","difficulty":"中"}]}',
        "QUICK": '{"items":[{"title":"简短问题","material":"必要已知条件","answer":{"referenceAnswer":"完整答案","accepted":["可接受答案"],"required":[["必答关键词","备选词"]],"hints":["一级提示","二级提示"],"quickSolution":"最短解析"}}]}',
        "LINKED": '{"items":[{"title":"关联填空标题","material":"共用题干","estimatedMinutes":10,"blanks":[{"id":"q1","label":"第1空问题","relation":"与下一空的联系","referenceAnswer":"答案","accepted":["答案"],"required":[],"hints":["提示"],"quickSolution":"解析"}]}]}',
        "COMPOSITE": '{"items":[{"title":"综合题标题","material":"共用题干","estimatedMinutes":10,"questions":[{"id":"q1","title":"第1问","relation":"与下一问的联系","referenceAnswer":"答案","accepted":["答案"],"required":[],"hints":["提示"],"quickSolution":"解析"}]}]}',
    }
    requirements = {
        "NORMAL": "每题独立、题干明确、答案唯一或具有明确判断标准。",
        "QUICK": "每题适合一题一屏快速作答，提供逐级提示和最短的正确解析。",
        "LINKED": "每套必须恰好4空，后空需要利用前空结论，relation 明确写出前后联系。",
        "COMPOSITE": "每套必须恰好4问，所有小问共用题干，难度递进，relation 明确写出小问之间的联系。",
    }
    prompt = f"""你是高中{req.subject}命题教师。围绕知识点“{req.concept_name}”生成 {req.count} 道/套{req.difficulty}难度题目。
模式：{req.mode}。{requirements[req.mode]}
补充要求：{req.requirement or '无'}
只输出合法 JSON，不要使用 Markdown，不要输出解释。所有 ID 在同一套题内唯一；答案必须准确完整。
JSON 格式示例：{schemas[req.mode]}"""
    content = llm.chat_completion(prompt, max_tokens=10000, timeout=150, retry_waits=((0, 0),))
    if not content:
        return {"items": []}
    try:
        match = re.search(r"\{.*\}", content, re.S)
        data = json.loads(match.group(0) if match else content)
        items = data.get("items") if isinstance(data, dict) else None
        if not isinstance(items, list):
            return {"items": []}
        return {"items": [_normalize(item, req.mode, req) for item in items[:req.count] if isinstance(item, dict)]}
    except (json.JSONDecodeError, AttributeError, TypeError):
        return {"items": []}
