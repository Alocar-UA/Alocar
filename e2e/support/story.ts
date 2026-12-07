/**
 * Links a test to Jira stories: a `@SCRUM-n` tag plus the `requirements` annotation
 * that the Xray reporter turns into a test-to-story link.
 */
export function story(...keys: string[]) {
  return {
    tag: keys.map((key) => '@' + key),
    annotation: [{ type: 'requirements', description: keys.join(',') }],
  };
}
