#!/usr/bin/env python3
"""Pairwise test case generator — thin wrapper over allpairspy.

Library: https://github.com/thombashi/allpairspy (pip install allpairspy)

Usage: python3 tools/pairwise.py '<factor-json>'
  e.g. python3 tools/pairwise.py '{"limit": ["null", "1000"], "pairs": ["none", "one"]}'
"""
import json
import sys
from collections import OrderedDict

from allpairspy import AllPairs


if __name__ == "__main__":
    factors = OrderedDict(json.loads(sys.argv[1]))
    cases = [dict(zip(factors.keys(), values)) for values in AllPairs(list(factors.values()))]
    print(json.dumps(cases, indent=1))
    full = 1
    for v in factors.values():
        full *= len(v)
    print(f"# factors={len(factors)} full={full} pairwise={len(cases)}", file=sys.stderr)
