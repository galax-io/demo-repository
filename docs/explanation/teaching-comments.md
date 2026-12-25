# Explanation: Why Every Action Is Commented

This repository is a teaching project. Someone should be able to open any file and understand how the stand works without reading anything else first.

## The rule

Every action carries a short comment that says what it does and, when it is not obvious, why:

- scenario steps and the order of requests;
- checks, and what a passing check proves;
- feeders and the data they generate;
- protocol settings (timeouts, queue declarations, serializers);
- build settings, dependencies and plugins;
- Compose services, healthchecks and ports;
- shell scripts.

## What comments must not do

- They do not hide a hack or a workaround. A workaround is removed once a `galax-io` capability replaces it, not explained away.
- They do not repeat the code word for word. Explain the purpose, the reason for a value, or the effect.

## Keeping comments true

A comment changes in the same commit as the code it describes. Snippets quoted in `docs/` stay verbatim excerpts of the file, comments included, so a changed comment means the page is updated too.

The rule is part of the repository constitution (Principle X) and of [CONTRIBUTING.md](../../CONTRIBUTING.md).
