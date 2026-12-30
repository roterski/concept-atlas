"""The shipped JSON schema accepts the example map and rejects malformed ones.

  .venv/bin/python test/schema.py
"""
import copy, json
from jsonschema import Draft202012Validator
from support import EXAMPLE, REPO, fail, run


def main():
    schema = json.loads((REPO / "resources/concept_atlas/map.schema.json").read_text())
    Draft202012Validator.check_schema(schema)
    validator = Draft202012Validator(schema)
    example = json.loads((EXAMPLE / "map.json").read_text())

    errors = list(validator.iter_errors(example))
    if errors:
        fail("the example map is rejected: %s" % errors[0].message)
    print("accepts the example map (%d nodes)" % len(example["nodes"]))

    def rejected(change, what):
        m = copy.deepcopy(example)
        change(m)
        if validator.is_valid(m):
            fail("the schema accepts a map with " + what)

    for field in schema["required"]:
        rejected(lambda m: m.pop(field), "no " + field)
    for field in ["title", "gist", "edgeType", "children", "childOrder"]:
        rejected(lambda m: m["nodes"]["r.1"].pop(field), "a node without " + field)
    rejected(lambda m: m["nodes"]["r.1"]["representations"].update(timeline={"status": "ready", "format": "html", "body": "x"}),
             "an unknown representation kind")
    rejected(lambda m: m["nodes"]["r.1"]["representations"]["analogy"].update(format="latex"), "an unknown body format")
    rejected(lambda m: m.update(status="done"), "an unknown status")
    rejected(lambda m: m["nodes"].update({"Not An Id": m["nodes"]["r.1"]}), "a node id that isn't a dotted path")
    print("rejects a map missing any top-level field, a node missing a required field, and unknown kinds and formats")

    interactive = lambda m, r: m["nodes"]["r.1"]["representations"].update(interactive=r)
    held = copy.deepcopy(example)
    interactive(held, {"status": "ready", "file": "interactive/r.1-7.html"})
    if not validator.is_valid(held):
        fail("the schema rejects an interactive view held as a file")
    rejected(lambda m: interactive(m, {"status": "ready", "format": "html", "body": "<p>x</p>"}), "an interactive view's body in the map")
    rejected(lambda m: interactive(m, {"status": "ready", "file": "../map.json"}), "an interactive file outside its folder")
    print("an interactive view is a file name, never a body")

    empty = {"concept": "x", "audience": "", "goal": "", "version": 0, "status": "filling", "root": None,
             "glossary": {}, "nodes": {}, "resolved": {}}
    if not validator.is_valid(empty):
        fail("the schema rejects the empty map `new` writes")
    print("accepts the empty map `new` writes")


if __name__ == "__main__":
    run(main)
