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

    # Walk up from the label until an ancestor holds the row's control, then take that control.
    #
    # A Compose Switch is not reported as android.widget.Switch: in the dump it is a plain clickable
    # View, which is why looking for the class name found nothing in the row that had the switch in
    # it. So the control is taken as the clickable node furthest to the right inside the row, which
    # is where a trailing control sits, and the row's own right edge is the last resort.
    node = label_node
    row = None
    for _ in range(6):
        node = parent.get(node)
        if node is None:
            break
        row = node
        clickable = [
            c for c in node.iter()
            if c.get("clickable") == "true" and centre(c) and c is not node
        ]
        if clickable:
            rightmost = max(clickable, key=lambda c: centre(c)[0])
            point = centre(rightmost)
            if point:
                print("%d %d" % point)
                return 0
        for candidate in node.iter():
            if candidate.get("class", "").endswith(("Switch", "CheckBox", "ToggleButton")):
                point = centre(candidate)
                if point:
                    print("%d %d" % point)
                    return 0

    # Nothing clickable in the row: tap the row's own trailing edge, where its control is drawn.
    bounds = (row if row is not None else label_node).get("bounds", "")
    parts = bounds.replace("][", ",").strip("[]").split(",")
    if len(parts) == 4:
        x1, y1, x2, y2 = (int(p) for p in parts)
        print("%d %d" % (x2 - (x2 - x1) // 8, (y1 + y2) // 2))
        return 0
    print("no control in the row that carries %r" % label, file=sys.stderr)
    return 1


if __name__ == "__main__":
    sys.exit(main())
