# Telemetry contract 1.0.0: examples

Copied without changes from `simulator/contract/examples/` (fleet telemetry simulator v1.0.1, contract
1.0.0). `TelemetryContractTest` reads them, so the backend is checked against the contract the simulator
follows. Only the telemetry and event examples are here: the backend does not send commands.

When the contract changes, copy the new examples here and update the test. The backend reads only the
fields it uses (position, speed, time, fault code and severity) and ignores the others, as the
contract asks of consumers; that is why the invalid examples about the battery or the lock state are
not here.
