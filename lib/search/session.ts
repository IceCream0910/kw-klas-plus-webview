let session = '';
export function setSearchSession(value: unknown) { session = typeof value === 'string' ? value : ''; }
export function getSearchSession() { return session; }
