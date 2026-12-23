/**
 * Runs one piece of work after the other, in the order of the calls. With requests side by side, an
 * answer from before a change could arrive after it and bring back what was there before.
 */
export function oneAtATime(): <Result>(work: () => Promise<Result>) => Promise<Result> {
  let last: Promise<unknown> = Promise.resolve();
  return (work) => {
    const next = last.then(work);
    last = next.catch(() => undefined);
    return next;
  };
}
