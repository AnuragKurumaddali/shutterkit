# 0003: Serial command queue per session

Date: 2026-12-22 · Status: accepted

## Decision
Public calls never block and can come from any thread. Setters enqueue a command on a per-session serial queue and run in call order. Frames are delivered on a dedicated analysis thread, keep-latest, one at a time.

## Why
Camera APIs on both platforms are stateful and order-sensitive. A single queue removes races between, say, a lens switch and a zoom call without asking callers to think about threads. Frames on their own thread keep analysis work off the main thread and the command queue.

## Consequences
Setter effects are asynchronous; callers observe the result through `state`. The backend hops to the main thread internally where the platform requires it.
