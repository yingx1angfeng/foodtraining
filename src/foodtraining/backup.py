"""Read the Android ft1 export and keep the fields used for analysis."""

import json
import math
import re
from dataclasses import dataclass
from datetime import date
from pathlib import Path
from typing import NamedTuple

MAX_BACKUP_BYTES = 32 * 1024 * 1024


class BackupError(ValueError):
    """The input cannot be analyzed as a FoodTraining backup."""


class Nutrients(NamedTuple):
    kcal: float
    protein_g: float
    carbs_g: float
    fat_g: float


@dataclass(frozen=True)
class Meal:
    day: date
    nutrients: Nutrients


@dataclass(frozen=True)
class Session:
    day: date
    minutes: int
    sets: int
    reps: int
    volume_kg: float


@dataclass(frozen=True)
class Backup:
    meals: tuple[Meal, ...]
    sessions: tuple[Session, ...]
    weights: dict[date, float]
    complete_days: frozenset[date]
    goals: Nutrients


def _field(value, kind: type, path: str):
    if type(value) is not kind:
        raise BackupError(f"{path}: expected {kind.__name__}")
    return value


def _date(value, path: str) -> date:
    if not isinstance(value, str) or not re.fullmatch(
        r"[0-9]{4}-[0-9]{2}-[0-9]{2}", value
    ):
        raise BackupError(f"{path}: expected YYYY-MM-DD")
    try:
        return date.fromisoformat(value)
    except ValueError as exc:
        raise BackupError(f"{path}: invalid calendar day") from exc


def _number(value, path: str, limit: float = 100_000) -> float:
    if type(value) not in (float, int) or not 0 <= value <= limit:
        raise BackupError(f"{path}: expected a number between 0 and {limit:g}")
    return float(value)


def _integer(value, path: str) -> int:
    if type(value) is not int or not 0 <= value <= 100_000:
        raise BackupError(f"{path}: expected an integer between 0 and 100000")
    return value


def _meal(item: dict, path: str) -> Meal:
    day = _date(item.get("d"), f"{path}.d")
    total = [0.0] * 4
    for index, portion in enumerate(_field(item.get("food"), list, f"{path}.food")):
        field = f"{path}.food[{index}]"
        portion = _field(portion, list, field)
        if len(portion) < 9 or portion[1] not in ("份", "克", "毫升"):
            raise BackupError(
                f"{field}: expected food, serving unit, nutrients and amount"
            )
        servings = _number(portion[8], f"{field}[8]") / (
            1 if portion[1] == "份" else 100
        )
        for i in range(4):
            total[i] += _number(portion[i + 2], f"{field}[{i + 2}]") * servings
    return Meal(day, Nutrients(*total))


def _session(item: dict, path: str) -> Session:
    day = _date(item.get("d"), f"{path}.d")
    minutes = _integer(item.get("minutes", 0), f"{path}.minutes")
    sets = reps = 0
    volume = 0.0
    for index, move in enumerate(_field(item.get("moves"), list, f"{path}.moves")):
        field = f"{path}.moves[{index}]"
        move = _field(move, dict, field)
        for j, pair in enumerate(_field(move.get("sets"), list, f"{field}.sets")):
            set_path = f"{field}.sets[{j}]"
            if not isinstance(pair, list) or len(pair) != 2:
                raise BackupError(f"{set_path}: expected [weight_kg, reps]")
            weight = _number(pair[0], f"{set_path}[0]")
            count = _integer(pair[1], f"{set_path}[1]")
            sets += 1
            reps += count
            volume += weight * count
    return Session(day, minutes, sets, reps, volume)


def parse_backup(payload) -> Backup:
    root = _field(payload, dict, "backup")
    if root.get("v") != "ft1":
        raise BackupError(
            "unsupported backup; export the Android JSON (ft1) from Settings"
        )
    goals = _field(root.get("goals", [0] * 4), list, "goals")
    if len(goals) != 4:
        raise BackupError("goals: expected four nutrient targets")
    meals = []
    for index, item in enumerate(_field(root.get("meals", []), list, "meals")):
        path = f"meals[{index}]"
        item = _field(item, dict, path)
        if not _field(item.get("draft", False), bool, f"{path}.draft"):
            meals.append(_meal(item, path))
    sessions = tuple(
        _session(_field(item, dict, f"sessions[{i}]"), f"sessions[{i}]")
        for i, item in enumerate(_field(root.get("sessions", []), list, "sessions"))
    )
    weights = {}
    for key, value in _field(root.get("weights", {}), dict, "weights").items():
        day = _date(key, "weights date")
        weight = _number(value, f"weights.{key}")
        if not weight:
            raise BackupError(f"weights.{key}: expected a positive weight")
        weights[day] = weight
    complete_days = frozenset(
        _date(key, "days date")
        for key, flag in _field(root.get("days", {}), dict, "days").items()
        if _field(flag, bool, f"days.{key}")
    )
    return Backup(
        tuple(meals),
        sessions,
        weights,
        complete_days,
        Nutrients(*(_number(value, f"goals[{i}]") for i, value in enumerate(goals))),
    )


def _finite_json_number(token: str) -> float:
    value = float(token)
    if not math.isfinite(value):
        raise BackupError("JSON contains a non-finite number")
    return value


def load_backup(path: Path) -> Backup:
    try:
        with path.open("rb") as stream:
            data = stream.read(MAX_BACKUP_BYTES + 1)
        if len(data) > MAX_BACKUP_BYTES:
            raise BackupError("backup exceeds 32 MiB; export again without photos")
        payload = json.loads(
            data.decode("utf-8-sig"),
            parse_constant=_finite_json_number,
            parse_float=_finite_json_number,
        )
    except (ValueError, OSError, RecursionError) as exc:
        if isinstance(exc, BackupError):
            raise
        raise BackupError(f"cannot read backup JSON ({type(exc).__name__})") from exc
    return parse_backup(payload)
