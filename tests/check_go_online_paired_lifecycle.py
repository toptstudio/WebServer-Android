#!/usr/bin/env python3
"""Go Online should start/stop the LAN and loopback listeners as one idempotent session."""
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SERVICE = (ROOT / "src/studio/topt/webserver/server/ServerService.java").read_text(encoding="utf-8")
ACTIVITY = (ROOT / "src/studio/topt/webserver/ui/SshTunnelActivity.java").read_text(encoding="utf-8")

start = SERVICE.split("private void handleStartSshTunnel()", 1)[1].split("private void ensureLocalServersStartedForTunnel()", 1)[0]
assert "ensureLocalServersStartedForTunnel();" in start, "Go Online must prepare both local listeners before SSH"
assert start.index("ensureLocalServersStartedForTunnel();") < start.index("if (sshTunnelManager.isRunning())"), "Reconcile local listeners even when SSH is already active"
assert "if (sshTunnelManager.isRunning())" in start and "scheduleSshTunnelHealthCheck();" in start, "An active SSH tunnel should be monitored, not restarted"
assert "if (sshTunnelRetryActive || sshTunnelAttemptInFlight) return;" in start, "Connect must not duplicate an in-progress SSH attempt"

prepare = SERVICE.split("private void ensureLocalServersStartedForTunnel()", 1)[1].split("private boolean isMainServerRunning()", 1)[0]
assert "if (isMainServerRunning())" in prepare, "Reuse an already-live LAN server"
assert "startMainServer();" in prepare, "Start the LAN listener only if it is missing/dead"
assert "ensureLocalhostServerRunning();" in prepare, "Ensure the SSH loopback listener exists"

start_main = SERVICE.split("private void startMainServer()", 1)[1].split("private void scheduleMainServerHealthCheck()", 1)[0]
assert "if (isMainServerRunning())" in start_main, "Main listener start must not rebind an active server"
assert "mainServer.isAlive()" in start_main, "Actual listener liveness must determine restart"

stop = SERVICE.split("private void handleStopSshTunnel(String reason)", 1)[1].split("private void persistSshTunnelState", 1)[0]
assert "stopMainServer();" in stop, "Disconnect must stop the LAN listener"
assert "stopLocalhostServer();" in stop, "Disconnect must stop the SSH loopback listener"
assert 'settings.put("server_running", false)' in stop, "Disconnect must persist local server as stopped"
assert "stopSelf();" in stop, "Coordinated stop must release the service"

stop_main = SERVICE.split("private void stopMainServer()", 1)[1].split("private void sendBindFailure()", 1)[0]
stop_local = SERVICE.split("private void stopLocalhostServer()", 1)[1].split("private void startMainServer()", 1)[0]
assert "if (mainServer.isAlive()) mainServer.stopServer();" in stop_main
assert "if (localhostServer.isAlive()) localhostServer.stopServer();" in stop_local

assert "ServerService.ACTION_START_SSH_TUNNEL" in ACTIVITY
assert "ServerService.ACTION_STOP_SSH_TUNNEL" in ACTIVITY
print("PASS: Go Online starts missing listeners, reuses live listeners, and disconnect stops both idempotently")
