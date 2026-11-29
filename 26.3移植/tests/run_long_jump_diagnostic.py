#!/usr/bin/env python3
"""Trace grounded frog and goat long jumps on an isolated 26.3 Fabric dedicated server."""

from run_frog_tongue import run_fixture


if __name__ == "__main__":
    run_fixture("long-jump", "LongJumpServerDiagnostic", "LONG_JUMP_DIAGNOSTIC_DONE", __doc__)
