import test from 'node:test';
import assert from 'node:assert/strict';
import { loadTypeScript } from './load-typescript.mjs';

const { getInAppRedirect, isPublicRoute } = await loadTypeScript(new URL('../lib/core/publicRoutes.ts', import.meta.url));

for (const path of ['/', '/?from=store', '/privacy', '/privacy/', '/tos#terms', '/changelog', '/download', '/require-update']) {
  test(`public: ${path}`, () => assert.equal(isPublicRoute(path), true));
}

test('native pages redirect unsupported apps to the update page', () => {
  assert.equal(getInAppRedirect('/feed?tab=home', true, false), '/require-update');
  assert.equal(getInAppRedirect('/modal/idCard', true, false), '/require-update');
});

test('compatible native apps enter the requested page and standalone browsers return home', () => {
  assert.equal(getInAppRedirect('/calendar', true, true), null);
  assert.equal(getInAppRedirect('/calendar', false, false), '/');
});

test('public pages and the update page do not redirect', () => {
  assert.equal(getInAppRedirect('/privacy', true, false), null);
  assert.equal(getInAppRedirect('/require-update?source=app', true, false), null);
  assert.equal(getInAppRedirect('/require-update', false, false), null);
});
for (const path of ['/feed', '/agent?conversation=1', '/support', '/calendar', '/privacy/extra', '/tos-extra']) {
  test(`native: ${path}`, () => assert.equal(isPublicRoute(path), false));
}
