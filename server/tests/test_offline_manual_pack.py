"""Tests for preparing the on-device PDF package; no model or network is used."""
import importlib.util
import tempfile
import unittest
from pathlib import Path

from pypdf import PdfWriter

ROOT = Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location("prepare_offline_manual", ROOT / "scripts" / "prepare_offline_manual.py")
MODULE = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MODULE)


# The car maker's PDF is not in git (copyright); these two run only where it has been placed locally.
NANO_PDF = ROOT / "server/sample_manual/nano_manual.pdf"
NEEDS_PDF = unittest.skipUnless(NANO_PDF.exists(), "server/sample_manual/nano_manual.pdf is not in this checkout")


class OfflineManualPackTests(unittest.TestCase):
    @NEEDS_PDF
    def test_current_pdf_preserves_page_numbers_and_source_identity(self):
        result = MODULE.prepare(ROOT / "server/sample_manual/nano_manual.pdf", "test_nano", "Test Nano manual")
        self.assertEqual(136, result["pdf_pages"])
        self.assertEqual("test_nano", result["car"])
        self.assertEqual(64, len(result["sha256"]))
        self.assertGreater(len(result["passages"]), 100)
        self.assertTrue(all(1 <= item["page"] <= 136 for item in result["passages"]))
        self.assertTrue(any(item["page"] == 89 and "psi" in item["text"] for item in result["passages"]))

    @NEEDS_PDF
    def test_car_id_cannot_escape_its_configuration(self):
        with self.assertRaises(ValueError):
            MODULE.prepare(ROOT / "server/sample_manual/nano_manual.pdf", "../another_car", "Invalid")

    def test_scanned_or_blank_documents_need_ocr(self):
        with tempfile.TemporaryDirectory() as folder:
            pdf = Path(folder) / "blank.pdf"
            writer = PdfWriter()
            writer.add_blank_page(width=200, height=200)
            writer.write(pdf)
            with self.assertRaisesRegex(ValueError, "OCR"):
                MODULE.prepare(pdf, "test", "Blank")

    def test_encrypted_documents_are_rejected(self):
        with tempfile.TemporaryDirectory() as folder:
            pdf = Path(folder) / "encrypted.pdf"
            writer = PdfWriter()
            writer.add_blank_page(width=200, height=200)
            writer.encrypt("test-password")
            writer.write(pdf)
            with self.assertRaisesRegex(ValueError, "unencrypted"):
                MODULE.prepare(pdf, "test", "Encrypted")


if __name__ == "__main__":
    unittest.main()
