import asyncio
import inspect
from types import SimpleNamespace

import pytest
from fastapi import HTTPException

from app.routers import readings
from app.routers.readings import get_daily


def test_daily_endpoint_accepts_date_range_params():
    sig = inspect.signature(get_daily)

    assert "start_date" in sig.parameters, "start_date param missing from get_daily"
    assert "end_date" in sig.parameters, "end_date param missing from get_daily"


def test_daily_endpoint_days_param_is_optional():
    sig = inspect.signature(get_daily)
    days_param = sig.parameters.get("days")

    assert days_param is not None
    assert days_param.default is not inspect.Parameter.empty, "days must have a default value"


# ── Who may look at a device's analysis (typical day, standby) ────────────────
# The admin portal's per-user view asks for a participant's device analysis. It used to
# be checked as if the administrator owned the device, so it was always refused.

class _OneAnswerDb:
    """Stands in for the database: remembers the query and gives one prepared answer."""

    def __init__(self, device):
        self.device = device
        self.sql = ""

    async def execute(self, statement):
        self.sql = str(statement)
        return SimpleNamespace(scalar_one_or_none=lambda: self.device)


def _request(user_id, is_admin):
    return SimpleNamespace(state=SimpleNamespace(user_id=user_id, is_admin=is_admin))


def test_admin_may_read_any_active_device_analysis():
    device = object()
    db = _OneAnswerDb(device)

    found = asyncio.run(readings._verify_device_read(db, 160, _request(1, True)))

    assert found is device
    assert "homes.user_id" not in db.sql, "an administrator is not limited to devices they own"
    assert "is_active" in db.sql, "a removed device stays hidden"


def test_participant_may_only_read_their_own_device_analysis():
    db = _OneAnswerDb(None)      # the device belongs to somebody else: nothing is found

    with pytest.raises(HTTPException) as refused:
        asyncio.run(readings._verify_device_read(db, 160, _request(7, False)))

    assert refused.value.status_code == 404
    assert "homes.user_id" in db.sql, "a participant's request is checked against the owner"


def test_admin_asking_for_a_missing_device_gets_not_found():
    with pytest.raises(HTTPException) as refused:
        asyncio.run(readings._verify_device_read(_OneAnswerDb(None), 999999, _request(1, True)))

    assert refused.value.status_code == 404


def test_only_the_two_analysis_views_are_open_to_admin():
    """Sending readings and every other device endpoint stay owner-only."""
    source = inspect.getsource(readings)
    assert source.count("await _verify_device_read(") == 2
    for view in (readings.get_standby_analysis, readings.get_hourly_profile):
        assert "_verify_device_read(" in inspect.getsource(view)
