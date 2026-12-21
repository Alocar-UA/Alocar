/** What an action on a page tells the user: it was done, or why it was not. */
export type Feedback =
  { kind: 'done'; message: string } | { kind: 'error'; message: string } | null;
