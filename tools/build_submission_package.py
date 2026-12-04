from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile


ROOT = Path(__file__).resolve().parents[1]
SUBMISSION = ROOT / "submission"
PROJECT_ZIP = SUBMISSION / "电影院票务预订管理系统_完整项目.zip"
FINAL_ZIP = SUBMISSION / "电影院票务预订管理系统_课程大作业最终提交包.zip"
DIVISION_PDF = SUBMISSION / "电影院票务预订管理系统_成员分工说明.pdf"
DIVISION_DOCX = SUBMISSION / "电影院票务预订管理系统_成员分工说明.docx"
SUBMISSION_README = SUBMISSION / "提交说明.md"

EXCLUDED_DIRS = {".git", ".idea", "target", "submission", "tmp", "output", "__pycache__"}
EXCLUDED_FILES = {".env", ".DS_Store"}
EXCLUDED_SUFFIXES = {".iml", ".pyc"}


def project_files():
    for path in sorted(ROOT.rglob("*")):
        relative = path.relative_to(ROOT)
        if any(part in EXCLUDED_DIRS for part in relative.parts):
            continue
        if path.is_dir():
            continue
        if path.name in EXCLUDED_FILES or path.suffix in EXCLUDED_SUFFIXES:
            continue
        yield path, relative


def write_project(zip_file: ZipFile) -> None:
    for path, relative in project_files():
        zip_file.write(path, Path("CinemaTicketSystem") / relative)


def build() -> None:
    SUBMISSION.mkdir(parents=True, exist_ok=True)
    if not DIVISION_PDF.is_file():
        raise FileNotFoundError(f"请先生成分工说明 PDF：{DIVISION_PDF}")
    if not DIVISION_DOCX.is_file():
        raise FileNotFoundError(f"请先生成分工说明 Word：{DIVISION_DOCX}")
    if not SUBMISSION_README.is_file():
        raise FileNotFoundError(f"缺少提交说明：{SUBMISSION_README}")

    with ZipFile(PROJECT_ZIP, "w", compression=ZIP_DEFLATED, compresslevel=9) as archive:
        write_project(archive)

    with ZipFile(FINAL_ZIP, "w", compression=ZIP_DEFLATED, compresslevel=9) as archive:
        write_project(archive)
        archive.write(DIVISION_PDF, DIVISION_PDF.name)
        archive.write(DIVISION_DOCX, DIVISION_DOCX.name)
        archive.write(SUBMISSION_README, SUBMISSION_README.name)

    print(PROJECT_ZIP)
    print(FINAL_ZIP)


if __name__ == "__main__":
    build()
