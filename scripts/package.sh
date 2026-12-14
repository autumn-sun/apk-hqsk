#!/bin/sh
# Resolve relative paths from any working directory.
exec python3 "$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)/package.py" "$@"
