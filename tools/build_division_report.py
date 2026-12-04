from pathlib import Path

from docx import Document
from docx.enum.section import WD_SECTION
from docx.enum.table import WD_CELL_VERTICAL_ALIGNMENT, WD_TABLE_ALIGNMENT
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Cm, Pt, RGBColor


ROOT = Path(__file__).resolve().parents[1]
OUTPUT = ROOT / "tmp" / "pdfs" / "电影院票务预订管理系统_成员分工说明.docx"
BODY_FONT = "Arial Unicode MS"


def set_cell_shading(cell, fill: str) -> None:
    tc_pr = cell._tc.get_or_add_tcPr()
    shd = tc_pr.find(qn("w:shd"))
    if shd is None:
        shd = OxmlElement("w:shd")
        tc_pr.append(shd)
    shd.set(qn("w:fill"), fill)


def set_cell_margins(cell, top=100, start=120, bottom=100, end=120) -> None:
    tc = cell._tc
    tc_pr = tc.get_or_add_tcPr()
    tc_mar = tc_pr.first_child_found_in("w:tcMar")
    if tc_mar is None:
        tc_mar = OxmlElement("w:tcMar")
        tc_pr.append(tc_mar)
    for margin, value in (("top", top), ("start", start), ("bottom", bottom), ("end", end)):
        node = tc_mar.find(qn(f"w:{margin}"))
        if node is None:
            node = OxmlElement(f"w:{margin}")
            tc_mar.append(node)
        node.set(qn("w:w"), str(value))
        node.set(qn("w:type"), "dxa")


def set_repeat_table_header(row) -> None:
    tr_pr = row._tr.get_or_add_trPr()
    tbl_header = OxmlElement("w:tblHeader")
    tbl_header.set(qn("w:val"), "true")
    tr_pr.append(tbl_header)


def set_cell_text(cell, text: str, bold=False, color=None, size=10.5) -> None:
    cell.text = ""
    paragraph = cell.paragraphs[0]
    paragraph.paragraph_format.space_after = Pt(0)
    run = paragraph.add_run(text)
    run.bold = bold
    run.font.size = Pt(size)
    run.font.name = BODY_FONT
    run._element.get_or_add_rPr().rFonts.set(qn("w:eastAsia"), BODY_FONT)
    run._element.get_or_add_rPr().rFonts.set(qn("w:ascii"), BODY_FONT)
    run._element.get_or_add_rPr().rFonts.set(qn("w:hAnsi"), BODY_FONT)
    if color:
        run.font.color.rgb = RGBColor(*color)


def add_table(doc, headers, rows, widths=None):
    table = doc.add_table(rows=1, cols=len(headers))
    table.alignment = WD_TABLE_ALIGNMENT.CENTER
    table.style = "Table Grid"
    table.autofit = False
    header = table.rows[0]
    set_repeat_table_header(header)
    for i, text in enumerate(headers):
        cell = header.cells[i]
        set_cell_text(cell, text, bold=True, color=(255, 255, 255), size=10)
        set_cell_shading(cell, "1F4E78")
        cell.vertical_alignment = WD_CELL_VERTICAL_ALIGNMENT.CENTER
        set_cell_margins(cell)
        if widths:
            cell.width = Cm(widths[i])
    for row_idx, values in enumerate(rows):
        row = table.add_row()
        for i, text in enumerate(values):
            cell = row.cells[i]
            set_cell_text(cell, str(text), size=9.5)
            cell.vertical_alignment = WD_CELL_VERTICAL_ALIGNMENT.TOP
            set_cell_margins(cell)
            if row_idx % 2:
                set_cell_shading(cell, "EAF2F8")
            if widths:
                cell.width = Cm(widths[i])
    doc.add_paragraph().paragraph_format.space_after = Pt(0)
    return table


def add_bullet(doc, text: str) -> None:
    p = doc.add_paragraph(style="List Bullet")
    p.paragraph_format.space_after = Pt(3)
    p.paragraph_format.line_spacing = 1.15
    p.add_run(text)


def add_page_number(section) -> None:
    p = section.footer.paragraphs[0]
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.add_run("第 ")
    field = OxmlElement("w:fldSimple")
    field.set(qn("w:instr"), "PAGE")
    p._p.append(field)
    p.add_run(" 页")


def build() -> None:
    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    doc = Document()
    section = doc.sections[0]
    section.page_width = Cm(21)
    section.page_height = Cm(29.7)
    section.top_margin = Cm(2.2)
    section.bottom_margin = Cm(2.0)
    section.left_margin = Cm(2.2)
    section.right_margin = Cm(2.2)
    add_page_number(section)

    styles = doc.styles
    normal = styles["Normal"]
    normal.font.name = BODY_FONT
    normal._element.rPr.rFonts.set(qn("w:eastAsia"), BODY_FONT)
    normal._element.rPr.rFonts.set(qn("w:ascii"), BODY_FONT)
    normal._element.rPr.rFonts.set(qn("w:hAnsi"), BODY_FONT)
    normal.font.size = Pt(10.5)
    normal.paragraph_format.line_spacing = 1.25
    normal.paragraph_format.space_after = Pt(5)
    for name, size, color in (
        ("Title", 19, (31, 78, 120)),
        ("Heading 1", 14, (31, 78, 120)),
        ("Heading 2", 12, (47, 84, 120)),
    ):
        style = styles[name]
        style.font.name = BODY_FONT
        style._element.rPr.rFonts.set(qn("w:eastAsia"), BODY_FONT)
        style._element.rPr.rFonts.set(qn("w:ascii"), BODY_FONT)
        style._element.rPr.rFonts.set(qn("w:hAnsi"), BODY_FONT)
        style.font.size = Pt(size)
        style.font.color.rgb = RGBColor(*color)
        style.font.bold = True
        style.paragraph_format.keep_with_next = True
        style.paragraph_format.space_before = Pt(10)
        style.paragraph_format.space_after = Pt(5)

    title = doc.add_paragraph(style="Title")
    title.alignment = WD_ALIGN_PARAGRAPH.CENTER
    title.add_run("电影院票务预订管理系统")
    subtitle = doc.add_paragraph()
    subtitle.alignment = WD_ALIGN_PARAGRAPH.CENTER
    subtitle.paragraph_format.space_after = Pt(14)
    run = subtitle.add_run("课程大作业成员分工说明")
    run.bold = True
    run.font.size = Pt(14)
    run.font.name = BODY_FONT
    run._element.get_or_add_rPr().rFonts.set(qn("w:eastAsia"), BODY_FONT)
    run._element.get_or_add_rPr().rFonts.set(qn("w:ascii"), BODY_FONT)
    run._element.get_or_add_rPr().rFonts.set(qn("w:hAnsi"), BODY_FONT)

    add_table(
        doc,
        ["项目", "内容"],
        [
            ["课程项目", "大模型辅助数据库设计与 JDBC 编程"],
            ["项目名称", "电影院票务预订管理系统"],
            ["协作仓库", "https://github.com/muer298/database"],
            ["最终基线", "main 分支，数据库契约 v1.1，第 1～4 周开发、测试、纠错与提交任务全部完成"],
            ["完成日期", "2026 年 12 月 4 日"],
        ],
        [3.3, 12.8],
    )

    doc.add_heading("一、成员信息与总体分工", level=1)
    add_table(
        doc,
        ["角色", "姓名", "学号", "主要负责模块"],
        [
            ["成员 A", "张云霞", "2024302111305", "需求分析、E-R 设计、关系模式、SQL、业务规则、AI 纠错与数据库验证"],
            ["成员 B", "马嘉悦", "2024302111042", "Java/JDBC、DAO、Service、事务、命令行入口与集成测试"],
        ],
        [2.0, 2.4, 3.4, 8.3],
    )
    p = doc.add_paragraph(
        "两名成员围绕同一份 schema-contract v1.1 协作：A 负责定义和验证数据库及业务规则，"
        "B 负责将规则落实为可运行的 Java/JDBC 程序；涉及表结构、状态或事务规则的改动均由双方交叉审核。"
    )
    p.paragraph_format.first_line_indent = Cm(0.74)

    doc.add_heading("二、成员 A 完成内容", level=1)
    add_bullet(doc, "完成需求分析、实体属性与联系说明、E-R 图设计，明确用户、电影、影厅、座位、场次、订单、电影票和场次座位占用等 8 个核心实体/关系。")
    add_bullet(doc, "完成关系模式与规范化分析，定义主键、外键、唯一约束、CHECK 约束、删除策略及状态枚举，并将数据库契约定稿为 v1.1。")
    add_bullet(doc, "编写并审核 create_tables.sql、insert_data.sql 和 query.sql，提供 8 张表、完整测试数据以及单表、连接、分组、嵌套和综合查询。")
    add_bullet(doc, "完成 B 第二周交付审核，按 8 项清单核对实体映射、排片冲突、座位初始化、状态流转、可售座位和购票设计，并给出状态流转白名单。")
    add_bullet(doc, "第三周编写 verify_transactions.sql，以 16 项 SQL 验证唯一约束、外键、CHECK、事务回滚、购票与退票闭环；实跑结果 16/16 PASS。")
    add_bullet(doc, "最终审核 B 的 12 项购票/退票业务规则，确认用户、场次、座位、订单金额、并发抢座、整单回滚、退票历史和范围边界均通过。")
    add_bullet(doc, "第四周汇总 4 个真实 AI 错误及人工修正过程，统一整理 A 的 16 项 SQL 验证与 B 的 9 项 Java 集成测试为 TC-01～TC-25，并完成报告、SQL 与 Java 源码一致性核对。")

    doc.add_heading("三、成员 B 完成内容", level=1)
    add_bullet(doc, "搭建 Java 17 Maven 项目，配置 MySQL Connector/J 8.4.0，完成 DBUtil 环境变量连接、Main 命令行入口及数据库连接验收。")
    add_bullet(doc, "实现 12 个领域模型及全部状态枚举，完成 User、Movie、Hall、Seat、Screening、Order、Ticket、SeatOccupancy 等 DAO 的 JDBC 映射和参数化 SQL。")
    add_bullet(doc, "实现电影和场次维护、排片时间冲突检测、场次座位自动初始化、可售座位查询以及经 A 审核的电影/场次状态流转白名单。")
    add_bullet(doc, "实现 BookingService 原子购票：用户与场次校验、座位归属校验、按 seat_id 升序加锁、订单与票生成、条件锁座、金额复核、失败回滚及有限死锁重试。")
    add_bullet(doc, "实现 RefundService 整单退票：校验订单所有者、订单/票状态和开场时间，原子更新票、座位与订单状态，并保留票号和座位快照历史。")
    add_bullet(doc, "编写 9 项 MySQL 集成测试，覆盖 DAO 映射、排片冲突、座位初始化、冻结用户、重复/跨厅座位、整单回滚、并发同座仅一人成功及退票幂等。")
    add_bullet(doc, "负责 README、三周交付文档、Git 分支合并和最终项目整理，确保 main 分支可编译、可运行且不包含数据库密码或个人 IDE 配置。")

    doc.add_heading("四、交叉审核与共同决策", level=1)
    add_table(
        doc,
        ["事项", "主要提出/执行者", "交叉审核结果"],
        [
            ["数据库契约 v1.1", "A 提出，B 联合审查", "release_date 改为 NOT NULL；统一金额、状态、外键和删除策略"],
            ["第二周 Java/JDBC", "B 实现，A 审核", "8 项中 7 项直接通过；状态流转规则补充后全部关闭"],
            ["第三周购票与退票", "B 实现，A 审核", "12 项业务规则全部通过，无需返工"],
            ["数据库事务验证", "A 编写，B 对照 Java 结果", "SQL 16/16 PASS；Java 集成测试 9 项通过"],
            ["第四周测试与提交", "A 汇总，B 复核并打包", "4 个 AI 纠错记录、25 项测试用例及一致性核对齐备"],
        ],
        [4.0, 4.0, 8.1],
    )

    doc.add_heading("五、模块与成果文件对应关系", level=1)
    add_table(
        doc,
        ["负责人", "模块", "主要成果位置"],
        [
            ["A", "需求、E-R 与规范化", "docs/er-diagram-v1.png；docs/关系模式与规范化分析.*"],
            ["A", "数据库定义与验证", "sql/create_tables.sql；insert_data.sql；query.sql；verify_transactions.sql"],
            ["A", "业务审核", "docs/week2-a-review-result.md；docs/week3-a-verification.md"],
            ["A", "第四周纠错与汇总", "docs/ai-assistance-corrections.md；test-cases-summary.md；week4-a-final-summary.md"],
            ["B", "Java/JDBC 与 DAO", "pom.xml；src/main/java/.../model；src/main/java/.../dao"],
            ["B", "业务事务服务", "BookingService.java；RefundService.java；ScreeningService.java"],
            ["B", "入口与自动化测试", "Main.java；CoreDaoIntegrationTest；BookingRefundIntegrationTest"],
            ["A/B", "统一接口与交付文档", "README.md；docs/schema-contract.md；docs/week*-delivery.md"],
        ],
        [2.0, 4.0, 10.1],
    )

    doc.add_heading("六、最终验收结论", level=1)
    add_bullet(doc, "项目包含 Maven 配置、Java 源码、数据库脚本、测试源码、设计文档和运行/验证截图，可直接导入 IntelliJ IDEA。")
    add_bullet(doc, "main 分支已完成第 1～4 周全部计划内任务；普通 Maven 测试通过，MySQL 8.4 环境下 9 项 Java 集成测试和 16 项 SQL 验证均已通过。")
    add_bullet(doc, "最终提交包已排除 .git、.idea、target、.env、数据库密码和操作系统临时文件，保留复现所需的源码、脚本与说明。")

    p = doc.add_paragraph()
    p.paragraph_format.space_before = Pt(14)
    p.alignment = WD_ALIGN_PARAGRAPH.RIGHT
    run = p.add_run("成员 A：张云霞    成员 B：马嘉悦\n2026 年 12 月 4 日")
    run.bold = True

    doc.core_properties.title = "电影院票务预订管理系统课程大作业成员分工说明"
    doc.core_properties.subject = "成员姓名、学号、负责模块及交叉审核记录"
    doc.core_properties.author = "张云霞、马嘉悦"
    doc.core_properties.keywords = "数据库设计,JDBC,课程大作业,成员分工"
    doc.save(OUTPUT)
    print(OUTPUT)


if __name__ == "__main__":
    build()
