"""Supported engine launcher with bounded connections and private access logs."""
import argparse
import ipaddress
import os

import uvicorn


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--host", default="127.0.0.1", type=ipaddress.ip_address)
    parser.add_argument("--port", default=8000, type=int)
    parser.add_argument("--ssl-certfile")
    parser.add_argument("--ssl-keyfile")
    parser.add_argument("--behind-local-tls-proxy", action="store_true",
                        help="Allow HTTP on the isolated interface of a TLS reverse proxy")
    options = parser.parse_args()
    if bool(options.ssl_certfile) != bool(options.ssl_keyfile):
        parser.error("Provide both the TLS certificate and key")
    if not options.host.is_loopback:
        if not os.environ.get("NEXVARY_API_TOKEN", "").strip():
            parser.error("Set NEXVARY_API_TOKEN for a network listener")
        if not options.ssl_certfile and not options.behind_local_tls_proxy:
            parser.error("Configure TLS for a network listener")
    from .api import app
    app.state.behind_local_tls_proxy = options.behind_local_tls_proxy
    uvicorn.run(app, host=str(options.host), port=options.port,
                ssl_certfile=options.ssl_certfile, ssl_keyfile=options.ssl_keyfile,
                proxy_headers=False, access_log=False, limit_concurrency=16,
                ws_max_size=32768, ws_max_queue=4, timeout_keep_alive=5)


if __name__ == "__main__":
    main()
