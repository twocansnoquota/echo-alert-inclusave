"""
Echo Alert x Inclusave Iteration 1 Server Entry Point.
Run: python app.py
- Phone Emulator UI: http://127.0.0.1:8120/
- Studio HUD CMS:    http://127.0.0.1:8120/studio
"""
import os
from server import Iteration1Handler, Iteration1Server

if __name__ == "__main__":
    host = os.environ.get("ITER1_HOST", "127.0.0.1")
    port = int(os.environ.get("ITER1_PORT", "8120"))
    srv = Iteration1Server((host, port), Iteration1Handler)
    print(f"Echo Alert x Inclusave Iteration 1 running at http://{host}:{port} (SIMULATED MODE)")
    print(f"Inclusave Studio HUD CMS at http://{host}:{port}/studio")
    try:
        srv.serve_forever()
    except KeyboardInterrupt:
        srv.shutdown()
