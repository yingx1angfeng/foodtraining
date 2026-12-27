"""Render offline HTML reports and CSV summaries from analyzed data."""

import csv
from html import escape
from typing import TextIO

from .analysis import Analysis
from .backup import Nutrients


def _daily_rows(analysis: Analysis):
    for row in analysis.rows:
        nutrients = (
            tuple(round(value, 2) for value in row.nutrients)
            if row.meals
            else ("",) * 4
        )
        yield (
            row.day.isoformat(),
            row.meals,
            int(row.complete) if row.meals else "",
            *nutrients,
            row.sessions,
            row.minutes,
            row.sets,
            row.reps,
            round(row.volume_kg, 2),
            row.weight_kg if row.weight_kg is not None else "",
        )


_HEADERS = (
    "date",
    "confirmed_meals",
    "complete_food_day",
    *Nutrients._fields,
    "sessions",
    "minutes",
    "sets",
    "reps",
    "volume_kg",
    "weight_kg",
)
_LABELS = (
    "日期",
    "已确认餐数",
    "完整饮食日",
    "千卡",
    "蛋白质 g",
    "碳水 g",
    "脂肪 g",
    "训练次数",
    "训练分钟",
    "组数",
    "重复次数",
    "训练容量 kg",
    "体重 kg",
)


def write_csv(analysis: Analysis, stream: TextIO) -> None:
    writer = csv.writer(stream, lineterminator="\n")
    writer.writerow(_HEADERS)
    writer.writerows(_daily_rows(analysis))


def write_html(analysis: Analysis, stream: TextIO) -> None:
    summary = analysis.summary()
    period = f"{summary['start']} 至 {summary['end']}" if analysis.end else "暂无记录"
    scale = max((row.nutrients.kcal for row in analysis.rows), default=0) or 1

    def display(value):
        return "—" if value is None or value == "" else escape(str(value))

    stream.write(f"""<!doctype html>
<html lang="zh-CN"><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>食练手记 · 数据报告</title>
<style>
body {{font: 16px/1.6 system-ui,sans-serif; color:#163B42; background:#F0F5F2}}
main {{max-width:1100px; margin:2rem auto; padding:0 1rem}}
dl {{display:grid; grid-template-columns: repeat(auto-fit,minmax(160px,1fr)); gap:1rem}}
dl div {{background:white; border-radius:12px; padding:.8rem 1rem}}
dd {{margin:0; font-size:1.25rem; font-weight:650}}
section {{overflow:auto}}
table {{border-collapse:collapse; background:white; width:100%}}
td, th {{padding:.45rem .6rem; text-align:right; white-space:nowrap; border-bottom:1px solid #ddd}}
td:first-child, th:first-child {{text-align:left}}
meter {{width:7rem; vertical-align:middle}}
</style>
<main>
<h1>食练手记 · 数据报告</h1>
<p>{escape(period)}</p>
<dl>
""")
    for label, value in (
        ("完整饮食日", summary["complete_food_days"]),
        ("完整日平均热量（千卡）", summary["complete_day_mean"]["kcal"]),
        ("热量均值占当前目标（%）", summary["mean_pct_of_current_goal"]["kcal"]),
        ("训练次数", summary["sessions"]),
        ("训练容量（kg）", summary["training_volume_kg"]),
        ("首末次体重差（kg）", summary["weight_change_kg"]),
    ):
        stream.write(f"<div><dt>{label}</dt><dd>{display(value)}</dd></div>\n")
    stream.write(
        "</dl><p>均值只使用有餐食且标记完整的日期。热量条也显示未标完整的记录日。"
        "训练容量为各组重量乘以次数之和，体重差取窗口内首末次测量。</p>\n"
        "<h2>逐日记录</h2><section><table><thead><tr>"
    )
    for label in _LABELS:
        stream.write(f'<th scope="col">{label}</th>')
    stream.write("</tr></thead><tbody>\n")
    for row, cells in zip(analysis.rows, _daily_rows(analysis), strict=True):
        stream.write("<tr>")
        for i, value in enumerate(cells):
            meter = (
                f' <meter min="0" max="{scale:g}" value="{row.nutrients.kcal:g}" '
                'aria-label="当日热量"></meter>'
                if i == 3 and row.meals
                else ""
            )
            stream.write(f"<td>{display(value)}{meter}</td>")
        stream.write("</tr>\n")
    stream.write("</tbody></table></section></main></html>\n")
