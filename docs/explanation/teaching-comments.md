# Explanation: This Is a Teaching Project

`demo-repository` is an educational project. Its purpose is that someone can open any file and understand how a Galaxio Gatling feature works, without reading anything else first. Code here is written to be read and copied.

## What gets a comment

Most actions that are not obvious carry a comment. For each one the comment answers three questions:

- **What is this feature?** For example, what a request-reply check or a Schema Registry subject is.
- **How does it work?** For example, how the reply is matched to the request, or how the schema reaches the simulation.
- **Why is it done this way?** For example, why a queue is declared durable, why `auto.register.schemas` is off, or why the check request differs from the first request.

Typical places: scenario steps and the order of requests, checks, feeders, protocol settings (timeouts, queue declarations, serializers), build settings and plugins, Compose services and healthchecks, and shell scripts.

Trivial lines, such as an import or a plain getter, need no comment.

## What comments must not do

- They do not hide a hack or a workaround. A workaround is removed once a `galax-io` capability replaces it, not explained away.
- They do not repeat the code word for word. Explain the purpose, the reason for a value, or the effect.

## Keeping comments true

A comment changes in the same commit as the code it describes. Snippets quoted in `docs/` stay verbatim excerpts of the file, comments included, so a changed comment means the page is updated too.

The rule is part of the repository constitution (Principle X) and of [CONTRIBUTING.md](../../CONTRIBUTING.md).
