## US-000027 notes

- `NeighborFinder` does not validate the kind: `callers` on a class would query a null fqn. The tool therefore looks the id up first and rejects anything that is not a `method` or `constructor` ("is not a method").
- Callees are names, callers are ids, both returned as a JSON array of strings; empty results return "No callees/callers found for <id>".
