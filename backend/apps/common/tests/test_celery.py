from config.celery import ping


def test_ping_task_runs_synchronously_and_returns_pong():
    result = ping.apply()
    assert result.get() == "pong"
