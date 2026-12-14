#!/bin/sh
exec python3 "$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)/switch_app.py" "$@"
