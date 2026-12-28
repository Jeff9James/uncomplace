"""Print the tap coordinates of the switch in the row that carries a given label.

The filter's widget switch is a Material Switch on the veil page. Tapping the row's text does not
move it: only the switch itself is the control, and a switch has no text of its own. So the node to
tap is the Switch that shares a row with the label, found in the uiautomator dump rather than
guessed from a screenshot.

Usage: widget_switch_tap.py <dump.xml> <label>
Prints "x y", or exits 1 with a reason on stderr.
"""
import sys
import xml.etree.ElementTree as ET


def centre(node):
    bounds = node.get("bounds", "")
    parts = bounds.replace("][", ",").strip("[]").split(",")
    if len(parts) != 4:
        return None
    x1, y1, x2, y2 = (int(p) for p in parts)
    return (x1 + x2) // 2, (y1 + y2) // 2


def main():
    if len(sys.argv) < 3:
        print("usage: widget_switch_tap.py <dump.xml> <label>", file=sys.stderr)
        return 2
    path, label = sys.argv[1], sys.argv[2]
    tree = ET.parse(path)
    root = tree.getroot()
    parent = {child: node for node in root.iter() for child in node}

    label_node = None
    for node in root.iter():
        text = (node.get("text") or "").strip()
        if text == label:
            label_node = node
            break
    if label_node is None:
        print("no node with text %r in the dump" % label, file=sys.stderr)
        return 1

    # Walk up from the label until an ancestor holds a Switch, then take that Switch.
    node = label_node
    for _ in range(6):
        node = parent.get(node)
        if node is None:
            break
        for candidate in node.iter():
            if candidate.get("class", "").endswith("Switch"):
                point = centre(candidate)
                if point:
                    print("%d %d" % point)
                    return 0
    print("no Switch in the row that carries %r" % label, file=sys.stderr)
    return 1


if __name__ == "__main__":
    sys.exit(main())
