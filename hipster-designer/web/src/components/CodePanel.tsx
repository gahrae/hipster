import { useState } from 'preact/hooks';
import type { AlgorithmDef, ParamValues } from '../algorithms.ts';
import { type CodeOptions, type ExpectedResult, HIPSTER_VERSION, type ProjectLinks, generateProject, validClassName, validPackageName } from '../codegen.ts';
import type { GraphModel } from '../model.ts';
import { zip } from '../zip.ts';

interface Props {
  model: GraphModel;
  algorithm: AlgorithmDef;
  params: ParamValues;
  options: CodeOptions;
  expected?: ExpectedResult;
  blocking: boolean;
  links?: ProjectLinks;
  onOptions: (o: CodeOptions) => void;
}

function download(name: string, data: BlobPart, type: string) {
  const url = URL.createObjectURL(new Blob([data], { type }));
  const a = document.createElement('a');
  a.href = url;
  a.download = name;
  a.click();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

export function CodePanel({ model, algorithm, params, options, expected, blocking, links, onOptions }: Props) {
  const [tab, setTab] = useState(0);
  const [copied, setCopied] = useState(false);
  const optionsValid = validClassName(options.className) && validPackageName(options.packageName);
  if (blocking) return <p class="hint">Fix the errors in the problem to generate the code.</p>;
  const files = optionsValid ? generateProject(model, algorithm, params, options, expected, links) : [];
  const labels = [`${options.className}.java`, `${options.className}Test.java`, 'pom.xml', 'README.md'];
  const shown = files.find((f) => f.path.endsWith('/' + labels[tab]) || f.path === labels[tab]);

  return (
    <div class="code-panel">
      <div class="row">
        <label>
          Package{' '}
          <input
            aria-label="Package"
            value={options.packageName}
            class={validPackageName(options.packageName) ? '' : 'invalid'}
            onInput={(e) => onOptions({ ...options, packageName: (e.target as HTMLInputElement).value.trim() })}
          />
        </label>
        <label>
          Class{' '}
          <input
            aria-label="Class"
            value={options.className}
            class={validClassName(options.className) ? '' : 'invalid'}
            onInput={(e) => onOptions({ ...options, className: (e.target as HTMLInputElement).value.trim() })}
          />
        </label>
      </div>
      {!optionsValid && <p class="error">Use a valid Java package (lower case, dots) and class name (starting with a capital).</p>}
      {optionsValid && (
        <>
          <div class="tabs small" role="tablist">
            {labels.map((label, i) => (
              <button type="button" role="tab" aria-selected={tab === i} class={tab === i ? 'active' : ''} onClick={() => setTab(i)}>
                {label}
              </button>
            ))}
          </div>
          {!shown
            ? <p class="hint" data-testid="test-hint">Run the search to generate the test: it checks the path and the cost found here.</p>
            : (
              <>
                <div class="row">
                  <button
                    type="button"
                    onClick={async () => {
                      await navigator.clipboard.writeText(shown.content);
                      setCopied(true);
                      setTimeout(() => setCopied(false), 1500);
                    }}
                  >
                    {copied ? 'Copied' : 'Copy'}
                  </button>
                  <button type="button" onClick={() => download(shown.path.split('/').pop()!, shown.content, 'text/plain')}>Download file</button>
                </div>
                <pre class="code" data-testid="code"><code>{shown.content}</code></pre>
              </>
            )}
          <div class="row">
            <button
              type="button"
              class="primary"
              onClick={() => download(`${options.className}.zip`, zip(files.map((f) => ({ ...f, path: `${options.className}/${f.path}` }))) as BlobPart, 'application/zip')}
            >
              Download Maven project
            </button>
          </div>
          <p class="hint">
            The project uses hipster-core {HIPSTER_VERSION}, which isn't on Maven Central yet: run <code>mvn install</code> in a
            clone of the Hipster repository first. The project's README.md explains how.{!expected && ' Run the search to include the test.'}
          </p>
        </>
      )}
    </div>
  );
}
