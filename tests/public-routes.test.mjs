import test from 'node:test';
import assert from 'node:assert/strict';
import { loadTypeScript } from './load-typescript.mjs';

const { getInAppRedirect, isPublicRoute } = await loadTypeScript(new URL('../lib/core/publicRoutes.ts', import.meta.url));

for (const path of ['/', '/?from=store', '/privacy', '/privacy/', '/tos#terms', '/changelog', '/download']) {
  test(`public: ${path}`, () => assert.equal(isPublicRoute(path), true));
}


test('compatible native apps enter the requested page and standalone browsers return home', () => {
  assert.equal(getInAppRedirect('/calendar', true), null);
  assert.equal(getInAppRedirect('/calendar', false), '/');
});

test('public pages and the update page do not redirect', () => {
  assert.equal(getInAppRedirect('/privacy', true), null);
});
for (const path of ['/feed', '/agent?conversation=1', '/support', '/calendar', '/privacy/extra', '/tos-extra']) {
  test(`native: ${path}`, () => assert.equal(isPublicRoute(path), false));
}
