# Tipax SMS relay (PHP + SQLite)
Place `tipax_bridge.php` at `https://adresyar.ir/sms/api/tipax_bridge.php` or change the endpoint in Android settings.
- PHP 8.1+, PDO_SQLITE, HTTPS, write access to a directory **outside the web root** are required.
- Configure `TIPAX_BRIDGE_DB_PATH` for a private SQLite location if the default is unavailable.
- Protect against global abuse with web-server rate limiting, firewall, and monitoring. Pair requests need approval by the actual Android device.
- Never commit production databases or device secrets to GitHub.
- This relay does **not** send SMS itself. SMS is sent only when the Android user taps the sending confirmation.
- Requests use JSON POST operations: register, poll, ack, pair_request, pair_status, approve_pair, send_job, job_status, report.
- The displayed 8-digit device ID is a locator, not a secret. Real device and sender authentication use randomly generated internal secrets.
- Retention: jobs are automatically purged after 30 days. Adjust policy as required.
- A deployed relay has not been tested in the current account. It must be installed before end-to-end functionality works.
