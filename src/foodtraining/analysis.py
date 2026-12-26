"""Aggregate recorded days in a calendar window without filling missing observations."""

from collections import defaultdict
from dataclasses import dataclass
from datetime import date, timedelta

from .backup import Backup, Nutrients


@dataclass
class Day:
    day: date
    meals: int = 0
    complete: bool = False
    nutrients: Nutrients = Nutrients(0, 0, 0, 0)
    sessions: int = 0
    minutes: int = 0
    sets: int = 0
    reps: int = 0
    volume_kg: float = 0.0
    weight_kg: float | None = None


@dataclass(frozen=True)
class Analysis:
    start: date | None
    end: date | None
    rows: tuple[Day, ...]
    goals: Nutrients

    def summary(self) -> dict:
        nutrition_days = [row for row in self.rows if row.meals]
        complete = [row for row in nutrition_days if row.complete]
        weights = [row.weight_kg for row in self.rows if row.weight_kg is not None]
        means = (
            Nutrients(
                *(
                    round(sum(row.nutrients[i] for row in complete) / len(complete), 2)
                    for i in range(4)
                )
            )
            if complete
            else Nutrients(None, None, None, None)
        )
        return {
            "start": self.start.isoformat() if self.start else None,
            "end": self.end.isoformat() if self.end else None,
            "logged_food_days": len(nutrition_days),
            "complete_food_days": len(complete),
            "confirmed_meals": sum(row.meals for row in nutrition_days),
            "complete_day_mean": means._asdict(),
            "mean_pct_of_current_goal": {
                name: round(mean / goal * 100, 1) if mean is not None and goal else None
                for name, mean, goal in zip(
                    Nutrients._fields, means, self.goals, strict=True
                )
            },
            "workout_days": sum(row.sessions > 0 for row in self.rows),
            "sessions": sum(row.sessions for row in self.rows),
            "training_minutes": sum(row.minutes for row in self.rows),
            "training_sets": sum(row.sets for row in self.rows),
            "training_reps": sum(row.reps for row in self.rows),
            "training_volume_kg": round(sum(row.volume_kg for row in self.rows), 2),
            "weight_readings": len(weights),
            "first_weight_kg": weights[0] if weights else None,
            "latest_weight_kg": weights[-1] if weights else None,
            "weight_change_kg": round(weights[-1] - weights[0], 2)
            if len(weights) > 1
            else None,
        }


def analyze(
    backup: Backup, days: int | None = None, end: date | None = None
) -> Analysis:
    if days is not None and not 1 <= days <= 3660:
        raise ValueError("days must be between 1 and 3660")
    rows: dict[date, Day] = {}
    nutrition = defaultdict(list)
    for meal in backup.meals:
        nutrition[meal.day].append(meal.nutrients)
    for day, meals in nutrition.items():
        rows[day] = Day(
            day,
            meals=len(meals),
            complete=day in backup.complete_days,
            nutrients=Nutrients(*(sum(values) for values in zip(*meals, strict=True))),
        )
    for session in backup.sessions:
        row = rows.setdefault(session.day, Day(session.day))
        row.sessions += 1
        row.minutes += session.minutes
        row.sets += session.sets
        row.reps += session.reps
        row.volume_kg += session.volume_kg
    for day, weight in backup.weights.items():
        rows.setdefault(day, Day(day)).weight_kg = weight

    upper = end if end is not None else max(rows, default=None)
    if upper is None:
        return Analysis(None, None, (), backup.goals)
    if days is None:
        lower = min((day for day in rows if day <= upper), default=upper)
    else:
        lower = upper - timedelta(days=min(days - 1, upper.toordinal() - 1))
    selected = tuple(rows[day] for day in sorted(rows) if lower <= day <= upper)
    return Analysis(lower, upper, selected, backup.goals)
