"""Every symbol the branch calls that the branch does not have, and every call that cannot match.

A parse check proves a file is shaped like Kotlin. It says nothing about whether the composable
being called exists, or whether it takes the arguments it is given - and that is how twelve call
sites for a file nobody committed got through. This walks the whole tree instead:

  1. every declaration in the branch: top-level functions (with their parameters), classes, objects
  2. every call to a name that the branch declares somewhere
  3. the call is only legal if the file imports that symbol, or is in the same package
  4. named arguments must exist on the declaration, and required parameters must be supplied

It cannot see inside Compose or Material, so it only judges symbols the branch defines. That is
exactly the class of error it exists to catch.
"""
import os
import re
import sys

ROOTS = ['app/src/main/java', 'app/src/test/java']
SKIP_DIRS = {'build', '.git'}

FUN = re.compile(r'^\s*(?:@\w+(?:\([^)]*\))?\s*)*(?:private |internal |public |suspend |inline |override |operator |tailrec )*fun\s+(?:<[^>]+>\s*)?(?:[\w.]+\.)?(\w+)\s*\(', re.M)
VAL = re.compile(r'^\s*(?:@\w+(?:\([^)]*\))?\s*)*(?:private |internal |public |const |lateinit )*(?:val|var)\s+(\w+)', re.M)
CLASS = re.compile(r'^\s*(?:@\w+(?:\([^)]*\))?\s*)*(?:private |internal |public |open |sealed |abstract |data |enum |annotation |value )*(?:class|interface|object)\s+(\w+)', re.M)
PACKAGE = re.compile(r'^package\s+([\w.]+)', re.M)
IMPORT = re.compile(r'^import\s+([\w.]+)(?:\s+as\s+(\w+))?', re.M)
CALL = re.compile(r'(?<![\w.])(\w+)\s*\(')
STDLIB = {'copy', 'get', 'set', 'invoke', 'equals', 'hashCode', 'toString', 'apply', 'also',
          'let', 'run', 'with', 'values', 'valueOf', 'iterator', 'next', 'compareTo', 'isEmpty'}

JAVA_ISH = {'Regex', 'IntArray', 'FloatArray', 'LongArray', 'DoubleArray', 'ByteArray',
           'BooleanArray', 'CharArray', 'ShortArray', 'Deprecated', 'String', 'StringBuilder',
           'Thread', 'Runnable', 'Exception', 'RuntimeException', 'IllegalStateException',
           'IllegalArgumentException', 'Object', 'Any', 'Pair', 'Triple', 'Result'}

BUILTINS = {
    'println', 'print', 'listOf', 'mutableListOf', 'mapOf', 'mutableMapOf', 'setOf',
    'mutableSetOf', 'arrayOf', 'emptyList', 'emptyMap', 'emptySet', 'lazy', 'remember',
    'mutableStateOf', 'require', 'check', 'error', 'runCatching', 'repeat', 'buildList',
    'buildMap', 'buildSet', 'let', 'run', 'with', 'apply', 'also', 'takeIf', 'takeUnless',
    'maxOf', 'minOf', 'max', 'min', 'abs', 'roundToInt', 'format', 'getString', 'getColor',
    'synchronized', 'assert', 'TODO', 'sequence', 'generateSequence', 'intArrayOf',
    'floatArrayOf', 'booleanArrayOf', 'doubleArrayOf', 'longArrayOf', 'charArrayOf',
}

KEYWORDS = {'if', 'for', 'while', 'when', 'catch', 'return', 'fun', 'class', 'object', 'super',
            'this', 'try', 'else', 'do', 'is', 'as', 'in', 'throw', 'val', 'var', 'switch'}


def mask_comments(text):
    """Blank out comments, keeping every newline so line numbers still match."""
    out = []
    i, quote = 0, None
    while i < len(text):
        ch = text[i]
        if quote:
            out.append(ch)
            if ch == quote and text[i - 1] != '\\':
                quote = None
            i += 1
            continue
        if ch in '"\'':
            quote = ch
            out.append(ch)
            i += 1
            continue
        if text.startswith('//', i):
            while i < len(text) and text[i] != '\n':
                out.append(' ')
                i += 1
            continue
        if text.startswith('/*', i):
            while i < len(text) and not text.startswith('*/', i):
                out.append('\n' if text[i] == '\n' else ' ')
                i += 1
            out.append('  ')
            i += 2
            continue
        out.append(ch)
        i += 1
    return ''.join(out)


def kt_files():
    for root in ROOTS:
        for base, dirs, files in os.walk(root):
            dirs[:] = [d for d in dirs if d not in SKIP_DIRS]
            for name in files:
                if name.endswith('.kt'):
                    yield os.path.join(base, name)


def split_top(text):
    """Split a parameter or argument list at its top-level commas."""
    # `->` in a function type would otherwise read as a closing angle bracket and collapse the
    # rest of the list into one parameter.
    text = text.replace('->', '  ')
    out, depth, current, quote = [], 0, '', None
    for ch in text:
        if quote:
            current += ch
            if ch == quote:
                quote = None
            continue
        if ch in '"\'`':
            quote = ch
            current += ch
            continue
        if ch in '([{<':
            depth += 1
        elif ch in ')]}>':
            depth -= 1
        if ch == ',' and depth == 0:
            out.append(current)
            current = ''
            continue
        current += ch
    if current.strip():
        out.append(current)
    return [part.strip() for part in out if part.strip()]


def matching_paren(text, open_index):
    depth, i, quote = 0, open_index, None
    while i < len(text):
        ch = text[i]
        if quote:
            if ch == quote and text[i - 1] != '\\':
                quote = None
        elif ch in '"\'`':
            quote = ch
        elif ch == '(':
            depth += 1
        elif ch == ')':
            depth -= 1
            if depth == 0:
                return i
        i += 1
    return -1


def parse_params(raw):
    """(name, has_default) for each parameter, ignoring the type."""
    # A KDoc comment between parameters carries commas and words that look like parameters.
    raw = re.sub(r'/\*.*?\*/', '', raw, flags=re.S)
    params = []
    for part in split_top(raw):
        part = part.replace('\n', ' ')
        if part.startswith('vararg '):
            part = part[len('vararg '):]
        has_default = '=' in part
        left = part.split('=', 1)[0].strip()
        name = left.split(':', 1)[0].strip()
        if re.fullmatch(r'\w+', name or ''):
            params.append((name, has_default))
    return params


def main():
    files = list(kt_files())
    decls = {}            # symbol -> (package, path, params or None)
    counts = {}
    for path in files:
        text = open(path).read()
        pkg = PACKAGE.search(text)
        pkg = pkg.group(1) if pkg else ''
        for m in FUN.finditer(text):
            name = m.group(1)
            if name in KEYWORDS:
                continue
            open_index = text.index('(', m.end() - 1)
            close = matching_paren(text, open_index)
            if close < 0:
                continue
            counts[name] = counts.get(name, 0) + 1
            decls.setdefault(name, (pkg, path, parse_params(text[open_index + 1:close])))
        for m in CLASS.finditer(text):
            counts[m.group(1)] = counts.get(m.group(1), 0) + 1
            decls.setdefault(m.group(1), (pkg, path, None))

    # Every import of the branch's own packages must name something the branch declares. This is
    # the check that would have caught twelve call sites for a composable nobody committed: the
    # import resolved to a symbol that did not exist anywhere in the tree.
    problems = []
    # Every name the branch imports from outside itself, with where it comes from. A file that
    # uses one of these without importing it does not compile, which is exactly the failure that
    # cost a build: ColumnScope used in a file that never imported it.
    outside = {}
    for path in files:
        text = open(path).read()
        for m in IMPORT.finditer(text):
            fqn = m.group(1)
            if fqn.startswith('app.uncomplace.') or fqn.endswith('.*'):
                continue
            # Only library types: Kotlin's and Java's own names are auto-imported or come in
            # through a star import, and judging those produces noise, not findings.
            if not (fqn.startswith('androidx.') or fqn.startswith('com.google.')):
                continue
            outside.setdefault(m.group(2) or fqn.split('.')[-1], fqn)
    declared = {}
    for path in files:
        text = open(path).read()
        pkg = PACKAGE.search(text)
        pkg = pkg.group(1) if pkg else ''
        names = set(m.group(1) for m in FUN.finditer(text)) | \
            set(m.group(1) for m in CLASS.finditer(text)) | \
            set(m.group(1) for m in VAL.finditer(text))
        declared.setdefault(pkg, set()).update(names)
    for path in files:
        text = open(path).read()
        for m in IMPORT.finditer(text):
            fqn = m.group(1)
            if not fqn.startswith('app.uncomplace.') or fqn.endswith('.*'):
                continue
            # Generated by the Android build, not written in the tree.
            if fqn in ('app.uncomplace.R', 'app.uncomplace.BuildConfig'):
                continue
            pkg, symbol = fqn.rsplit('.', 1)
            if symbol not in declared.get(pkg, set()):
                line = text.count('\n', 0, m.start()) + 1
                problems.append((path, line, f'imports {fqn}, which this branch does not declare'))
    for path in files:
        text = open(path).read()
        masked = mask_comments(text)
        pkg = PACKAGE.search(text)
        pkg = pkg.group(1) if pkg else ''
        imported = set()
        star = False
        for m in IMPORT.finditer(text):
            imported.add(m.group(2) or m.group(1).split('.')[-1])
            if m.group(1).endswith('.*'):
                star = True
        # a known outside symbol used here but never imported here. String literals are blanked
        # first: the word "Dialog" in a label is not the type.
        code = re.sub(r'"[^"\n]*"', lambda m: ' ' * len(m.group(0)), masked)
        used = set(re.findall(r'(?<![\w.])([A-Z]\w+)', code))
        for symbol in sorted(used):
            if symbol not in outside or symbol in imported or star:
                continue
            if any(symbol in names for names in declared.values()):
                continue
            line = code[:re.search(r'(?<![\w.])' + symbol + r'\b', code).start()].count('\n') + 1
            problems.append((path, line, f'{symbol} comes from {outside[symbol]} and is not '
                                        f'imported here'))

        for m in CALL.finditer(masked):
            name = m.group(1)
            if name in KEYWORDS or name in STDLIB:
                continue
            if name not in decls:
                # A call to a name the branch does not declare is either an outside symbol this
                # check cannot judge (Compose, Android, a lambda parameter) or a typo. Telling
                # those apart needs types, which is the compiler's job, so it is not judged here.
                continue
            decl_pkg, decl_path, params = decls[name]
            # Only a name the tree declares exactly once can be judged: a common method name
            # (get, draw, render) is usually a member call, not a missing import.
            unambiguous = counts.get(name, 0) == 1
            if decl_pkg != pkg and name not in imported and unambiguous and not star \
                    and name[:1].isupper():
                line = text.count('\n', 0, m.start()) + 1
                problems.append((path, line, f'{name}() is defined in {decl_pkg or "<root>"} '
                                            f'({decl_path}) and not imported here'))
                continue
            # Two declarations with one name means overloads, and this cannot tell which one a
            # call means. Only a name with exactly one declaration is judged.
            if params is None or counts.get(name, 0) != 1:
                continue
            open_index = m.end() - 1
            close = matching_paren(text, open_index)
            if close < 0:
                continue
            raw_args = text[open_index + 1:close]
            # A comment inside an argument list would otherwise hide the named argument after it.
            raw_args = re.sub(r'//[^\n]*', '', raw_args)
            args = split_top(raw_args)
            after = text[close + 1:]
            after = after[1:] if after.startswith('\n') else after
            trailing_lambda = after.lstrip().startswith('{')
            # A name imported from outside the tree is not the tree's declaration of that name.
            if name in imported and decl_pkg and not decl_pkg.startswith('app.uncomplace'):
                continue
            if name in imported and decl_path.startswith('app/src/test'):
                continue
            names = [p[0] for p in params]
            required = [p[0] for p in params if not p[1]]
            named, positional = [], 0
            for arg in args:
                arg = arg.replace('\n', ' ').strip()
                if '=' in arg.split('{')[0] and re.match(r'^\w+\s*=', arg):
                    named.append(arg.split('=', 1)[0].strip())
                else:
                    positional += 1
            if trailing_lambda:
                positional += 1
            line = text.count('\n', 0, m.start()) + 1
            for arg in named:
                if arg not in names:
                    problems.append((path, line, f'{name}() has no parameter "{arg}" '
                                                f'(it takes {", ".join(names)})'))
            # Positional arguments fill the parameters the named ones did not, in order.
            covered = set(named)
            remaining = [n for n in names if n not in named]
            if trailing_lambda:
                # The trailing lambda fills the last parameter, not the first free one.
                positional -= 1
                if names:
                    covered.add(names[-1])
            covered |= set(remaining[:max(0, positional)])
            missing = [r for r in required if r not in covered]
            if missing:
                problems.append((path, line, f'{name}() is missing required '
                                            f'{", ".join(missing)}'))

    seen = set()
    unique = []
    for item in problems:
        key = (item[0], item[2])
        if key in seen:
            continue
        seen.add(key)
        unique.append(item)
    for path, line, message in unique:
        print(f'{path}:{line}: {message}')
    print(f'--- {len(unique)} problems in {len(files)} files')
    return 1 if unique else 0


if __name__ == '__main__':
    sys.exit(main())
