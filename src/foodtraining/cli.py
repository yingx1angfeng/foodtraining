"""Command-line interface for FoodTraining."""

import argparse
import json
import sys
from contextlib import nullcontext
from datetime import date
from pathlib import Path

from .analysis import analyze
from .backup import BackupError, load_backup
from .report import write_csv, write_html


def _day(value: str) -> date:
    try:
        result = date.fromisoformat(value)
        if result.isoformat() == value:
            return result
    except ValueError:
        pass
    raise argparse.ArgumentTypeError("expected YYYY-MM-DD")


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        prog="foodtraining", description="Analyze Android ft1 backups offline"
    )
    commands = parser.add_subparsers(dest="command", required=True)
    for name, help_text in (
        ("analyze", "print summary statistics as JSON"),
        ("report", "generate an offline HTML report"),
        ("export", "export daily totals as CSV"),
    ):
        command = commands.add_parser(name, help=help_text)
        command.add_argument("backup", type=Path, help="Android JSON backup")
        command.add_argument(
            "--days", type=int, default=30 if name == "report" else None
        )
        command.add_argument(
            "--end", type=_day, help="last day, defaults to the latest observation"
        )
        if name != "analyze":
            command.add_argument(
                "--output", "-o", type=Path, help="new output file, defaults to stdout"
            )
        if name == "export":
            command.add_argument("--format", choices=("csv",), default="csv")
    args = parser.parse_args(argv)

    try:
        result = analyze(load_backup(args.backup), args.days, args.end)
        if args.command == "analyze":
            print(
                json.dumps(
                    result.summary(), ensure_ascii=False, indent=2, allow_nan=False
                )
            )
        else:
            output = (
                args.output.open("x", encoding="utf-8", newline="")
                if args.output
                else nullcontext(sys.stdout)
            )
            with output as stream:
                writer = write_html if args.command == "report" else write_csv
                writer(result, stream)
    except (BackupError, ValueError, OSError) as exc:
        print(f"foodtraining: {exc}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
