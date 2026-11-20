"""练习页快速答疑：无状态、不创建对话、不读写数据库。"""
from concurrent.futures import ThreadPoolExecutor, TimeoutError as FutureTimeoutError
from typing import Literal

from fastapi import APIRouter
from pydantic import BaseModel, Field

from services import llm

router = APIRouter()
_executor = ThreadPoolExecutor(max_workers=4, thread_name_prefix="quick-solve")


class QuickSolveRequest(BaseModel):
    material: str = Field(default="", max_length=4000)
    question: str = Field(min_length=1, max_length=2000)
    student_answer: str = Field(default="", max_length=2000, alias="studentAnswer")
    reference_answer: str = Field(default="", max_length=4000, alias="referenceAnswer")
    quick_solution: str = Field(default="", max_length=4000, alias="quickSolution")
    mode: Literal["direct", "hint", "overview", "similar", "check"] = "direct"

    model_config = {"populate_by_name": True}


def _normalize(value: str) -> str:
    return "".join(value.lower().split()).replace("（", "(").replace("）", ")").replace("。", ".")


def _fallback(req: QuickSolveRequest) -> str:
    if req.mode == "hint":
        return f"突破口：{req.quick_solution or '对照你的答案与参考答案，先找出缺失的条件、公式或关键结论。'}"
    if req.mode == "overview":
        core = req.reference_answer or "先确定题目考查的核心知识点，再对应题目给出的条件。"
        step = req.quick_solution or "圈出已知条件和问题关键词，联想与之直接对应的定义、公式或反应规律。"
        return (f"核心结论：{core}\n关键一步：{step}\n"
                "下一步提示：先独立写出一个简短答案，再展开解析逐项核对。\n"
                f"完整解析：{step}\n参考答案：{req.reference_answer or '请根据上述思路整理答案。'}")
    if req.mode == "similar":
        return (f"题目：不看原题答案，请说明下面这道题的核心判断依据，并举出一个运用相同规律的新例子。原题：{req.question}\n"
                "参考答案：能正确说明原题的核心规律，并举出条件、规律和结论相符的新例子。\n"
                "解析：重点检查新例子是否与原题使用同一概念、公式或反应规律。")
    if req.mode == "check":
        right = _normalize(req.student_answer) == _normalize(req.reference_answer)
        return ("判定：回答正确\n反馈：同类题已完成，可以回到原题巩固一次。"
                if right else "判定：需要修正\n反馈：答案还未覆盖关键点，请对照解析再调整一次。")
    solution = req.quick_solution or "先定位题目考查的核心规律，再代入已知条件。"
    answer = req.reference_answer or "请结合上述思路补全答案。"
    return f"最快思路：{solution}\n参考答案：{answer}"


@router.post("/api/quick-solve")
def quick_solve(req: QuickSolveRequest):
    if req.mode == "hint":
        task = "只指出学生答案中最关键的缺失或错误，并给一个突破口，不公布完整答案，不反问，不超过 100 字。"
    elif req.mode == "overview":
        task = ("严格按以下四行标签输出，每行内容简洁，不添加其他标题：\n"
                "核心结论：直接给出答案或核心判断，不超过 60 字。\n"
                "关键一步：指出最关键的方法或依据，不超过 70 字。\n"
                "下一步提示：给一个学生能立即执行的小动作，不反问，不超过 50 字。\n"
                "完整解析：用最多三个短步骤说明，不超过 180 字。")
    elif req.mode == "similar":
        task = ("根据原题考点生成一道难度相当、情境或数字不同的简短同类题，用于答错后的即时巩固。"
                "不要重复原题。严格只输出三行：\n题目：...\n参考答案：...\n解析：...")
    elif req.mode == "check":
        task = ("判断学生对同类题的答案是否正确，语义等价即算正确，不要求逐字一致。"
                "严格只输出两行：\n判定：回答正确 或 需要修正\n反馈：用不超过 80 字说明关键依据或缺失点。")
    else:
        task = "先给结论，再用最多三个短步骤解释。直接解决当前问题，不强制反问，不扩展无关内容，不超过 240 字。"
    prompt = f"""你是帮助学生快速解决当前练习题的助手。{task}

题干材料：{req.material or '无'}
当前问题：{req.question}
学生答案：{req.student_answer or '未作答'}
本题参考解析：{req.quick_solution}
本题参考答案：{req.reference_answer}

请用简洁中文输出，若学生答案有误，先指出缺失或错误的关键点。"""
    # 完全一致的同类题答案先在本地判定，不再消耗一次模型调用。
    if req.mode == "check" and req.student_answer.strip() and _normalize(req.student_answer) == _normalize(req.reference_answer):
        return {"ok": True, "content": "判定：回答正确\n反馈：同类题已完成，可以回到原题巩固一次。",
                "engine": "local-check", "fallback": False}

    # 模型 SDK 的网络超时偶尔会晚于设定值；外层硬限时确保学生不会一直等待。
    max_wait = {"similar": 25, "check": 20, "hint": 25}.get(req.mode, 35)
    future = _executor.submit(llm.chat_completion, prompt, max_tokens=3000,
                              timeout=max_wait, retry_waits=((0, 0),))
    try:
        content = future.result(timeout=max_wait + 2)
    except (FutureTimeoutError, Exception):
        future.cancel()
        content = None
    if content and content.strip():
        return {"ok": True, "content": content.strip(), "engine": llm.PROVIDER, "fallback": False}
    return {"ok": True, "content": _fallback(req), "engine": "built-in", "fallback": True}
