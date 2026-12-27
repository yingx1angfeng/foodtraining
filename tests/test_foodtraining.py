import csv
import json
from datetime import date
from pathlib import Path

import pytest

from foodtraining.analysis import analyze
from foodtraining.backup import BackupError, load_backup, parse_backup
from foodtraining.cli import main

DEMO = Path(__file__).resolve().parents[1] / "examples" / "demo-backup.json"


def test_sample_matches_android_portions_and_complete_day_rules():
    result = analyze(load_backup(DEMO))
    assert [day.day.isoformat() for day in result.rows] == [
        "2026-11-29",
        "2026-11-30",
        "2026-12-01",
        "2026-12-02",
        "2026-12-03",
    ]
    assert result.rows[0].nutrients == pytest.approx((330, 16.5, 40, 11.45))
    assert result.rows[2].nutrients.kcal == 130
    summary = result.summary()
    assert summary["complete_food_days"] == 2
    assert summary["confirmed_meals"] == 3
    assert summary["complete_day_mean"]["kcal"] == 1090
    assert summary["mean_pct_of_current_goal"]["kcal"] == 57.4
    assert summary["training_sets"] == 5
    assert summary["training_reps"] == 50
    assert summary["training_minutes"] == 60
    assert summary["training_volume_kg"] == 496
    assert summary["weight_change_kg"] == -0.3


def test_explicit_calendar_window_includes_both_endpoints():
    result = analyze(load_backup(DEMO), days=3, end=date(2026, 12, 1))
    assert result.start == date(2026, 11, 29)
    assert result.end == date(2026, 12, 1)
    assert result.summary()["sessions"] == 1
    assert result.summary()["complete_food_days"] == 1
    assert result.summary()["weight_change_kg"] is None


def test_empty_backup_and_unconfigured_goals():
    result = analyze(parse_backup({"v": "ft1"}))
    assert not result.rows
    assert result.summary()["weight_change_kg"] is None
    assert result.summary()["mean_pct_of_current_goal"]["kcal"] is None
    earliest = analyze(parse_backup({"v": "ft1"}), days=10, end=date.min)
    assert earliest.start == date.min
    assert earliest.end == date.min


@pytest.mark.parametrize("days", [0, -1, 3661])
def test_invalid_window(days):
    with pytest.raises(ValueError, match="days"):
        analyze(load_backup(DEMO), days=days)


@pytest.mark.parametrize(
    ("payload", "field"),
    [
        ([], "backup"),
        ({"version": 1}, "unsupported backup"),
        ({"v": "ft1", "goals": [0]}, "goals"),
        ({"v": "ft1", "goals": [True, 0, 0, 0]}, r"goals\[0\]"),
        ({"v": "ft1", "meals": [{"d": "2026-02-30"}]}, r"meals\[0\].d"),
        ({"v": "ft1", "meals": [{"d": "2026-02-01", "food": [[]]}]}, r"food\[0\]"),
        (
            {
                "v": "ft1",
                "sessions": [{"d": "2026-02-01", "moves": [{"sets": [[10]]}]}],
            },
            "sets",
        ),
        (
            {
                "v": "ft1",
                "sessions": [{"d": "2026-02-01", "moves": [{"sets": [[0, -1]]}]}],
            },
            "sets",
        ),
        ({"v": "ft1", "weights": {"2026-02-01": 0}}, "weights"),
        ({"v": "ft1", "weights": {"20260201": 70}}, "weights date"),
        ({"v": "ft1", "days": {"2026-02-01": "true"}}, "days"),
    ],
)
def test_payload_validation(payload, field):
    with pytest.raises(BackupError, match=field):
        parse_backup(payload)


@pytest.mark.parametrize(
    "content", [b"{", b"\xff", b'{"v":"ft1","weights":{"2026-01-01":NaN}}']
)
def test_rejects_bad_json_and_nonfinite_numbers(tmp_path, content):
    source = tmp_path / "broken.json"
    source.write_bytes(content)
    with pytest.raises(BackupError):
        load_backup(source)


def test_read_limit_and_missing_file(tmp_path, monkeypatch):
    source = tmp_path / "too-big.json"
    with pytest.raises(BackupError, match="cannot read"):
        load_backup(source)
    source.write_bytes(b'{"v":"ft1"}')
    monkeypatch.setattr("foodtraining.backup.MAX_BACKUP_BYTES", 8)
    with pytest.raises(BackupError, match="exceeds"):
        load_backup(source)


def test_legacy_android_export_can_omit_optional_sections(tmp_path):
    source = tmp_path / "older.json"
    source.write_text('{"v":"ft1","goals":[0,0,0,0],"meals":[]}', encoding="utf-8-sig")
    assert not load_backup(source).meals


def test_cli_outputs_and_existing_file_safeguard(tmp_path, capsys):
    report = tmp_path / "report.html"
    table = tmp_path / "daily.csv"

    assert main(["analyze", str(DEMO)]) == 0
    assert json.loads(capsys.readouterr().out)["sessions"] == 2
    assert main(["report", str(DEMO), "--days", "7", "-o", str(report)]) == 0
    html = report.read_text(encoding="utf-8")
    assert "<meter " in html and "1090.0" in html and "496.0" in html
    assert "2026-11-27 至 2026-12-03" in html and "https://" not in html

    assert main(["export", str(DEMO), "--format", "csv", "-o", str(table)]) == 0
    with table.open(newline="", encoding="utf-8") as stream:
        rows = list(csv.DictReader(stream))
    assert len(rows) == 5
    training_only = rows[1]
    assert training_only["kcal"] == ""
    assert training_only["volume_kg"] == "216.0"
    assert main(["report", str(DEMO), "-o", str(report)]) == 1
    assert report.read_text(encoding="utf-8") == html
    assert "foodtraining:" in capsys.readouterr().err


def test_cli_invalid_input_does_not_create_output(tmp_path, capsys):
    output = tmp_path / "report.html"
    assert main(["report", str(DEMO), "--days", "0", "-o", str(output)]) == 1
    assert not output.exists()
    assert "days" in capsys.readouterr().err
    with pytest.raises(SystemExit) as exc:
        main(["analyze", str(DEMO), "--end", "20261203"])
    assert exc.value.code == 2
