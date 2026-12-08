/**
 * Links a test to its Jira issues. Every key becomes a `@SCRUM-n` tag (filter with `--grep`).
 * Only the stories also become the `requirements` annotation, which the Xray reporter turns into a
 * test-to-requirement link: Xray refuses the whole import when that names an issue that is not a
 * requirement (a Task such as SCRUM-361), so tasks are only tagged.
 */
export function links({ stories = [], tasks = [] }: { stories?: string[]; tasks?: string[] }) {
  return {
    tag: [...stories, ...tasks].map((key) => '@' + key),
    annotation:
      stories.length > 0 ? [{ type: 'requirements', description: stories.join(',') }] : [],
  };
}

/** A test that proves one or more stories. */
export function story(...keys: string[]) {
  return links({ stories: keys });
}

/** A test that belongs to a task, with no story to prove: tagged, not linked in Xray. */
export function task(...keys: string[]) {
  return links({ tasks: keys });
}
