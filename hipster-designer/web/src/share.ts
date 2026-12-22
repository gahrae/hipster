/** Encodes the notation of a problem in the URL fragment, so it can be shared as a link. */

export function encodeShare(text: string): string {
  const bytes = new TextEncoder().encode(text);
  let binary = '';
  for (const b of bytes) binary += String.fromCharCode(b);
  return btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

export function decodeShare(encoded: string): string | undefined {
  try {
    const base64 = encoded.replace(/-/g, '+').replace(/_/g, '/');
    const binary = atob(base64 + '='.repeat((4 - (base64.length % 4)) % 4));
    const bytes = Uint8Array.from(binary, (c) => c.charCodeAt(0));
    return new TextDecoder('utf-8', { fatal: true }).decode(bytes);
  } catch {
    return undefined;
  }
}

/** Share state kept in the fragment: #g=<problem>&a=<algorithm>. */
export function readFragment(hash: string): { text?: string; algorithm?: string } {
  const params = new URLSearchParams(hash.replace(/^#/, ''));
  const g = params.get('g');
  return { text: g ? decodeShare(g) : undefined, algorithm: params.get('a') ?? undefined };
}

export function makeFragment(text: string, algorithm: string): string {
  return `#g=${encodeShare(text)}&a=${encodeURIComponent(algorithm)}`;
}
