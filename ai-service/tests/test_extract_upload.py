import io
import unittest

from docx import Document
from fastapi import FastAPI
from fastapi.testclient import TestClient

from routers import extract


class ExtractUploadTest(unittest.TestCase):
    def setUp(self):
        self.app = FastAPI()
        self.app.include_router(extract.router)
        self.client = TestClient(self.app)
        self.seen = {}

        def fake_extract(text, doc_type):
            self.seen = {"text": text, "doc_type": doc_type}
            return {"concepts": [], "engine": "test"}

        self.original_extract = extract.llm.extract_knowledge
        extract.llm.extract_knowledge = fake_extract

    def tearDown(self):
        extract.llm.extract_knowledge = self.original_extract

    @staticmethod
    def docx_bytes(text):
        document = Document()
        document.add_paragraph(text)
        output = io.BytesIO()
        document.save(output)
        return output.getvalue()

    def test_docx_is_parsed_without_shared_file_path(self):
        response = self.client.post(
            "/api/extract/file",
            data={"doc_id": "12", "doc_type": "A"},
            files={"file": ("lesson.docx", self.docx_bytes("氧化还原反应与电子转移"),
                            "application/vnd.openxmlformats-officedocument.wordprocessingml.document")},
        )
        self.assertEqual(200, response.status_code, response.text)
        body = response.json()
        self.assertTrue(body["ok"], body)
        self.assertEqual(12, body["doc_id"])
        self.assertIn("氧化还原反应", self.seen["text"])
        self.assertEqual("A", self.seen["doc_type"])

    def test_empty_document_returns_explicit_failure(self):
        response = self.client.post(
            "/api/extract/file",
            data={"doc_id": "13"},
            files={"file": ("empty.docx", self.docx_bytes(""),
                            "application/vnd.openxmlformats-officedocument.wordprocessingml.document")},
        )
        self.assertEqual(200, response.status_code, response.text)
        self.assertFalse(response.json()["ok"])


if __name__ == "__main__":
    unittest.main()
