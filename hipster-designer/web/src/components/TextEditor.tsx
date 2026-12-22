import { StreamLanguage } from '@codemirror/language';
import { type Diagnostic as CmDiagnostic, lintGutter, setDiagnostics } from '@codemirror/lint';
import { Annotation, EditorState, Compartment } from '@codemirror/state';
import { EditorView } from '@codemirror/view';
import { basicSetup } from 'codemirror';
import { useEffect, useRef } from 'preact/hooks';
import type { Diagnostic } from '../notation.ts';

const external = Annotation.define<boolean>();

const notation = StreamLanguage.define({
  token(stream) {
    if (stream.eatSpace()) return null;
    if (stream.match('#')) {
      stream.skipToEnd();
      return 'comment';
    }
    if (stream.sol() && stream.match(/^(directed|undirected|node|start|goal|heuristic|h|pos)\b/)) return 'keyword';
    if (stream.match(/^(--|->|<-)/)) return 'operator';
    if (stream.match(/^-?\d+(\.\d+)?([eE][-+]?\d+)?\b/)) return 'number';
    if (stream.match(/^(none|distance|table)\b/)) return 'atom';
    stream.match(/^\S+/);
    return 'variableName';
  },
});

const wrapping = new Compartment();

/** The text is a grid when its first line that isn't blank or a comment is "grid ...". */
function isGrid(text: string): boolean {
  return /^(?:\s*(?:#.*)?\n)*\s*grid\b/.test(text);
}

interface Props {
  text: string;
  diagnostics: Diagnostic[];
  onChange: (text: string) => void;
}

export function TextEditor({ text, diagnostics, onChange }: Props) {
  const container = useRef<HTMLDivElement>(null);
  const view = useRef<EditorView | undefined>(undefined);
  const onChangeRef = useRef(onChange);
  onChangeRef.current = onChange;

  useEffect(() => {
    view.current = new EditorView({
      parent: container.current!,
      state: EditorState.create({
        doc: text,
        extensions: [
          basicSetup,
          notation,
          lintGutter(),
          wrapping.of(isGrid(text) ? [] : EditorView.lineWrapping),
          EditorView.contentAttributes.of({ 'aria-label': 'Problem as text' }),
          EditorView.updateListener.of((u) => {
            if (u.docChanged && !u.transactions.some((t) => t.annotation(external))) {
              onChangeRef.current(u.state.doc.toString());
            }
          }),
        ],
      }),
    });
    return () => view.current?.destroy();
  }, []);

  // Map rows of a grid are easier to read without wrapping
  const grid = isGrid(text);
  useEffect(() => {
    view.current!.dispatch({ effects: wrapping.reconfigure(grid ? [] : EditorView.lineWrapping) });
  }, [grid]);

  // Text changed outside the editor (canvas edits, undo, examples)
  useEffect(() => {
    const v = view.current!;
    const current = v.state.doc.toString();
    if (current !== text) {
      v.dispatch({ changes: { from: 0, to: current.length, insert: text }, annotations: external.of(true) });
    }
  }, [text]);

  useEffect(() => {
    const v = view.current!;
    const doc = v.state.doc;
    const cm: CmDiagnostic[] = diagnostics
      .filter((d) => d.line <= doc.lines)
      .map((d) => {
        const line = doc.line(d.line);
        return { from: line.from, to: Math.max(line.from, line.to), severity: d.severity, message: d.message };
      });
    v.dispatch(setDiagnostics(v.state, cm));
  }, [diagnostics, text]);

  return <div class="editor" ref={container} data-testid="text-editor" />;
}
