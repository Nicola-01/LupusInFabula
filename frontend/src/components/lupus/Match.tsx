/** Splits `text` around the first case-insensitive occurrence of `query`: [before, match, after]; match is "" if absent. */
export function splitMatch(text: string, query: string): [string, string, string] {
  const i = query ? text.toLowerCase().indexOf(query.toLowerCase()) : -1;
  if (i < 0) return [text, "", ""];
  return [text.slice(0, i), text.slice(i, i + query.length), text.slice(i + query.length)];
}

/** `text` with the part matching `query` underlined in brass. One <span>, so a flex parent's gap can't split the name. */
export function Match({ text, query }: { text: string; query: string }) {
  const [before, match, after] = splitMatch(text, query.trim());
  return (
    <span>
      {before}
      {match && <span className="underline decoration-lf-brass decoration-2 underline-offset-4">{match}</span>}
      {after}
    </span>
  );
}
