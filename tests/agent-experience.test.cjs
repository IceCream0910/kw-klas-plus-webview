const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const ts = require('typescript');
const React = require('react');
const { JSDOM } = require('jsdom');

function load(relative, overrides = {}) {
    const module = { exports: {} };
    const source = fs.readFileSync(path.resolve(__dirname, '..', relative), 'utf8');
    const code = ts.transpileModule(source, {
        fileName: relative.replace(/\.js$/, '.jsx'),
        compilerOptions: { jsx: ts.JsxEmit.ReactJSX, esModuleInterop: true, module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
    }).outputText;
    new Function('require', 'module', 'exports', code)(name => overrides[name] ?? require(name), module, module.exports);
    return module.exports;
}

const passthrough = ({ children }) => children;
const motion = Object.fromEntries(['article', 'aside', 'button', 'div', 'h1', 'span'].map(tag => [
    tag, ({ initial, animate, exit, variants, transition, ...props }) => React.createElement(tag, props)
]));
const AgentComposer = load('components/agent/AgentComposer.js', {
    './AgentComposer.module.css': {}, '@reacticons/ionicons': () => null, './SearchContextCard': () => null,
    'border-beam': { BorderBeam: passthrough }, 'framer-motion': { useReducedMotion: () => true }
}).default;
const promptPool = load('lib/agentConfig.js').STARTER_PROMPTS;
function loadExperience(stream) {
    return load('components/agent/AgentExperience.js', {
        '../../lib/core/nativeApp': { hasKlasSession: () => false, isNativeFeatureCompatible: () => false },
        '../../lib/core/klasNativeBridge': {}, '../../lib/search/agentContext': { agentSearchContext: value => value },
        '../../lib/search/session': { getSearchSession: () => '' }, 'next/head': () => null,
        'framer-motion': { AnimatePresence: passthrough, motion }, '@reacticons/ionicons': () => null,
        'react-markdown': passthrough, 'remark-gfm': () => {}, 'thinking-orbs': { ThinkingOrb: () => null },
        './AgentComposer': AgentComposer, './SearchContextCard': () => null, '../common/BottomSheet': () => null,
        '../../lib/agentConfig': { STARTER_PROMPTS: promptPool }, '../../lib/agentClientTools': { TOOL_LABELS: {} },
        '../../lib/agentStream': {
            fetchConversation: async () => ({ messages: [] }), fetchConversations: async () => ({ conversations: [] }), ...stream
        },
        '../../styles/Agent.module.css': {}
    }).default;
}

async function withRoot(run) {
    const dom = new JSDOM('<div id="root"></div>', { url: 'https://local.test/agent', pretendToBeVisual: true });
    const { window } = dom;
    const globals = { window, document: window.document, localStorage: window.localStorage, FileReader: window.FileReader, IS_REACT_ACT_ENVIRONMENT: true,
        requestAnimationFrame: window.requestAnimationFrame.bind(window), cancelAnimationFrame: window.cancelAnimationFrame.bind(window) };
    const previous = Object.keys(globals).map(key => [key, Object.getOwnPropertyDescriptor(global, key)]);
    Object.assign(global, globals);
    window.HTMLElement.prototype.scrollTo = () => {};
    const root = require('react-dom/client').createRoot(document.getElementById('root'));
    const render = element => React.act(async () => root.render(element));
    try { await run(window, render); }
    finally {
        await React.act(async () => root.unmount());
        for (const [key, descriptor] of previous) {
            if (descriptor) Object.defineProperty(global, key, descriptor);
            else delete global[key];
        }
        window.close();
    }
}

function setTextarea(window, element, text) {
    Object.getOwnPropertyDescriptor(window.HTMLTextAreaElement.prototype, 'value').set.call(element, text);
}

test('a click during Korean composition waits for the committed input; composition Enter does not send', async t => {
    t.mock.timers.enable({ apis: ['setTimeout'] });
    await withRoot(async (window, render) => {
        const submissions = [];
        const change = () => {}; // Simulate a parent store that has not published the latest draft yet.
        await render(React.createElement(AgentComposer, { value: '한', onChange: change, onSubmit: text => submissions.push(text) }));
        const textarea = document.querySelector('textarea');
        const send = document.querySelector('[aria-label="보내기"]');
        const composition = (event, data) => textarea.dispatchEvent(new window.CompositionEvent(event, { bubbles: true, data }));
        await React.act(async () => {
            textarea.focus();
            composition('compositionstart', '');
            textarea.dispatchEvent(new window.KeyboardEvent('keydown', { key: 'Enter', bubbles: true, isComposing: true }));
            send.click();
        });
        assert.deepEqual(submissions, []);
        await React.act(async () => t.mock.timers.tick(0));
        assert.deepEqual(submissions, []);
        await React.act(async () => composition('compositionend', '글'));
        await React.act(async () => {
            setTextarea(window, textarea, '한글');
            textarea.dispatchEvent(new window.InputEvent('input', { bubbles: true, data: '글', inputType: 'insertText' }));
            t.mock.timers.tick(0);
        });
        assert.deepEqual(submissions, ['한글']);

        await React.act(async () => {
            composition('compositionstart', '');
            textarea.dispatchEvent(new window.KeyboardEvent('keydown', { key: 'Enter', bubbles: true, keyCode: 229 }));
            composition('compositionend', '끝');
            t.mock.timers.tick(0);
        });
        assert.deepEqual(submissions, ['한글']);

        await React.act(async () => {
            composition('compositionstart', '');
            composition('compositionend', '자');
            send.click();
            setTextarea(window, textarea, '한글자');
            textarea.dispatchEvent(new window.InputEvent('input', { bubbles: true, data: '자', inputType: 'insertText' }));
            t.mock.timers.tick(0);
        });
        assert.deepEqual(submissions, ['한글', '한글자']);
    });
});

test('ordinary Enter reads the textarea and attachment-only send still works', async () => {
    await withRoot(async (window, render) => {
        const submissions = [];
        const onSubmit = text => submissions.push(text);
        await render(React.createElement(AgentComposer, { value: '보', onSubmit }));
        const textarea = document.querySelector('textarea');
        await React.act(async () => {
            setTextarea(window, textarea, '보내기');
            textarea.dispatchEvent(new window.KeyboardEvent('keydown', { key: 'Enter', shiftKey: true, bubbles: true, cancelable: true }));
        });
        assert.deepEqual(submissions, []);
        await React.act(async () => textarea.dispatchEvent(new window.KeyboardEvent('keydown', { key: 'Enter', bubbles: true, cancelable: true })));
        await render(React.createElement(AgentComposer, { value: '', attachments: [{ id: 'one', name: '한글.txt' }], onSubmit }));
        await React.act(async () => document.querySelector('[aria-label="보내기"]').click());
        assert.deepEqual(submissions, ['보내기', '']);
    });
});

test('queued IME send uses the latest callback and attachment or search context', async t => {
    t.mock.timers.enable({ apis: ['setTimeout'] });
    await withRoot(async (window, render) => {
        const calls = [];
        const attachment = { id: 'one', name: '이전.txt' };
        const composer = props => React.createElement(AgentComposer, props);
        await render(composer({ attachments: [attachment], onSubmit: () => calls.push('old') }));
        const textarea = document.querySelector('textarea');
        const composition = type => textarea.dispatchEvent(new window.CompositionEvent(type, { bubbles: true }));
        const clickSend = () => document.querySelector('[aria-label="보내기"]').click();
        await React.act(async () => { composition('compositionstart'); clickSend(); composition('compositionend'); });
        await render(composer({ onSubmit: () => calls.push('removed') }));
        await React.act(async () => t.mock.timers.tick(0));
        assert.deepEqual(calls, []);

        await React.act(async () => composition('compositionstart'));
        await React.act(async () => { clickSend(); composition('compositionend'); });
        await render(composer({ searchContext: { references: [{}] }, onSubmit: text => calls.push(['new', text]) }));
        await React.act(async () => t.mock.timers.tick(0));
        assert.deepEqual(calls, [['new', '']]);
    });
});

test('mode and conversation changes discard in-progress composition and release normal input', async t => {
    t.mock.timers.enable({ apis: ['setTimeout'] });
    await withRoot(async (window, render) => {
        const notifications = [];
        const changes = [];
        const submissions = [];
        const update = (mode, conversationId, value) => render(React.createElement(AgentComposer, {
            mode, conversationId, value, onChange: text => changes.push(text),
            onCompositionEnd: () => notifications.push('end'), onSubmit: text => submissions.push(text)
        }));
        await update('agent', 'first', '저장');
        const textarea = document.querySelector('textarea');
        const composition = type => textarea.dispatchEvent(new window.CompositionEvent(type, { bubbles: true }));
        const input = (text, inputType, isComposing = false) => {
            setTextarea(window, textarea, text);
            textarea.dispatchEvent(new window.InputEvent('input', { bubbles: true, inputType, isComposing }));
        };
        for (const [mode, id, draft] of [['agent', 'second', '저장'], ['search', undefined, '검색 초안']]) {
            await React.act(async () => {
                composition('compositionstart');
                input('폐기할 조합', 'insertCompositionText', true);
                document.querySelector('[aria-label="보내기"]').click();
            });
            await update(mode, id, draft);
            assert.equal(document.querySelector('textarea'), textarea);
            assert.equal(textarea.value, draft);
            await React.act(async () => {
                input('폐기할 조합', 'insertCompositionText', true);
                composition('compositionend');
                input('폐기할 낱말', 'insertText');
                t.mock.timers.tick(0);
            });
            assert.equal(textarea.value, draft);
            assert.deepEqual(changes, []);
            assert.deepEqual(submissions, []);
        }
        assert.deepEqual(notifications, ['end', 'end']);
        await React.act(async () => input('새로운 입력', 'insertText'));
        assert.deepEqual(changes, ['새로운 입력']);
    });
});

test('five prompts stay stable across rerenders and submit their labels into a new conversation', async t => {
    const random = t.mock.method(Math, 'random', () => 0);
    const requests = [];
    const AgentExperience = loadExperience({ async streamAgent(request, { onEvent }) {
        requests.push(request);
        onEvent('content.delta', { delta: '답변' });
        onEvent('run.completed', { status: 'completed' });
    } });
    await withRoot(async (window, render) => {
        const app = props => React.createElement(React.StrictMode, null, React.createElement(AgentExperience, props));
        await render(app({}));
        const labels = () => [...document.querySelectorAll('button')].map(button => button.textContent)
            .filter(label => promptPool.some(prompt => prompt.label === label));
        const first = labels();
        assert.equal(new Set(first).size, 5);
        assert.equal(random.mock.callCount(), 5);
        await render(app({ initialDraft: '새 초안' }));
        assert.deepEqual(labels(), first);
        assert.equal(random.mock.callCount(), 5);
        const clickPrompt = label => [...document.querySelectorAll('button')].find(button => button.textContent === label).click();
        await React.act(async () => clickPrompt(first[0]));
        await React.act(async () => document.querySelector('[aria-label="새 대화"]').click());
        assert.equal(labels().length, 5);
        assert.equal(random.mock.callCount(), 10);
        await React.act(async () => clickPrompt(labels()[1]));
        assert.deepEqual(requests.map(request => request.message), [first[0], first[1]]);
        assert.notEqual(requests[0].conversationId, requests[1].conversationId);
        assert.ok(requests.every(request => !('previousResponseId' in request) && !('history' in request)));
    });
});

test('AgentExperience sends the composer text even when its draft prop is stale', async () => {
    const requests = [];
    const AgentExperience = loadExperience({ async streamAgent(request, { onEvent }) {
        requests.push(request);
        onEvent('run.completed', { status: 'completed', responseId: 'resp_done' });
    } });
    await withRoot(async (window, render) => {
        await render(React.createElement(AgentExperience, { initialDraft: '질' }));
        await React.act(async () => {
            setTextarea(window, document.querySelector('textarea'), '질문');
            document.querySelector('[aria-label="보내기"]').click();
        });
        assert.deepEqual(requests.map(request => request.message), ['질문']);
    });
});

test('a failed tool continuation drops only unconfirmed text and leaves the prompt and saved snippet', async () => {
    let sentInitialRequest = false;
    const AgentExperience = loadExperience({ async streamAgent(request, { onEvent }) {
        if (request.type === 'message' && !sentInitialRequest) {
            sentInitialRequest = true;
            onEvent('content.delta', { delta: '저장된 안내' });
            onEvent('tool.requested', { name: 'getGrades', callId: 'call_one', responseId: 'resp_one', arguments: null });
            onEvent('run.completed', { status: 'waiting_tool', responseId: 'resp_one' });
        } else {
            onEvent('content.delta', { delta: '폐기할 일부 응답' });
            onEvent('run.failed', { message: '모델 연결 실패' });
        }
    } });
    await withRoot(async (_window, render) => {
        await render(React.createElement(AgentExperience, { initialDraft: '기존 질문' }));
        await React.act(async () => document.querySelector('[aria-label="보내기"]').click());
        assert.match(document.body.textContent, /기존 질문/);
        assert.equal(document.body.textContent.match(/저장된 안내/g)?.length, 1);
        assert.doesNotMatch(document.body.textContent, /폐기할 일부 응답/);
        assert.match(document.body.textContent, /답변을 만들지 못했어요. 모델 연결 실패/);
        await React.act(async () => document.querySelector('[aria-label="답변 다시 생성"]').click());
        assert.equal(document.body.textContent.match(/답변을 만들지 못했어요/g)?.length, 2);
        assert.doesNotMatch(document.body.textContent, /폐기할 일부 응답/);
        assert.ok(document.querySelector('[aria-label="답변 다시 생성"]'));
    });
});

test('retry of an attachment-only failure resends that file and never borrows an earlier question', async () => {
    const requests = [];
    const AgentExperience = loadExperience({ async streamAgent(request, { onEvent }) {
        requests.push(request);
        if (requests.length === 1) {
            onEvent('content.delta', { delta: '이전 답변' });
            onEvent('run.completed', { status: 'completed', responseId: 'resp_one' });
        } else {
            onEvent('run.failed', { message: '일시적인 오류' });
        }
    } });
    await withRoot(async (window, render) => {
        await render(React.createElement(AgentExperience, { initialDraft: '이전 질문' }));
        const send = () => document.querySelector('[aria-label="보내기"]').click();
        await React.act(async () => send());
        const fileInput = document.querySelector('input[type="file"]');
        Object.defineProperty(fileInput, 'files', { value: [new window.File(['data'], '자료.txt', { type: 'text/plain' })] });
        await React.act(async () => {
            fileInput.dispatchEvent(new window.Event('change', { bubbles: true }));
            await new Promise(resolve => setImmediate(() => setImmediate(resolve)));
        });
        assert.ok(document.querySelector('[aria-label="자료.txt 첨부 제거"]'));
        await React.act(async () => send());
        await React.act(async () => document.querySelector('[aria-label="답변 다시 생성"]').click());
        assert.deepEqual(requests.map(request => request.message), ['이전 질문', '', '']);
        assert.deepEqual(requests[2].attachments, [{ name: '자료.txt', mimeType: 'text/plain', dataUrl: 'data:text/plain;base64,ZGF0YQ==' }]);
        assert.deepEqual(requests[2].attachments, requests[1].attachments);
        assert.notEqual(requests[2].messageId, requests[1].messageId);
        await React.act(async () => document.querySelector('[aria-label="새 대화"]').click());
        assert.equal(document.querySelector('[aria-label="답변 다시 생성"]'), null);
        const textarea = document.querySelector('textarea');
        await React.act(async () => {
            setTextarea(window, textarea, '새 질문');
            textarea.dispatchEvent(new window.InputEvent('input', { bubbles: true, inputType: 'insertText' }));
        });
        await React.act(async () => send());
        assert.deepEqual(requests.at(-1).attachments, []);
        assert.notEqual(requests.at(-1).conversationId, requests[2].conversationId);
    });
});

test('restored retry is available for the paired text turn and unavailable without original file data', async () => {
    const requests = [];
    const searchContext = { references: [{ title: '최근 공지' }] };
    for (const attachments of [[{ name: '자료.txt', mimeType: 'text/plain' }], []]) {
        const AgentExperience = loadExperience({
            fetchConversation: async () => ({ messages: [
                { id: 'prior', role: 'user', content: '오래된 질문' },
                { id: 'user', role: 'user', content: attachments.length ? '' : '다시 물을 질문', attachments, searchContext },
                { id: 'answer', role: 'assistant', content: '마지막 답변' }
            ] }),
            async streamAgent(request, { onEvent }) {
                requests.push(request);
                onEvent('run.completed', { status: 'completed' });
            }
        });
        await withRoot(async (_window, render) => {
            await render(React.createElement(AgentExperience));
            const retry = document.querySelector('[aria-label="답변 다시 생성"]');
            if (attachments.length) assert.equal(retry, null);
            else await React.act(async () => retry.click());
        });
    }
    assert.deepEqual(requests.map(({ message, searchContext }) => ({ message, searchContext })), [
        { message: '다시 물을 질문', searchContext }
    ]);
});

test('a delayed title updates the header after the answer is complete', async t => {
    t.mock.timers.enable({ apis: ['setTimeout'] });
    let conversationId, titleReady = false;
    const AgentExperience = loadExperience({
        async streamAgent(request, { onEvent }) {
            conversationId = request.conversationId;
            onEvent('content.delta', { delta: '완료된 답변' });
            onEvent('run.completed', { status: 'completed' });
        },
        async fetchConversations() {
            return { conversations: conversationId ? [{
                id: conversationId, title: titleReady ? '생성된 제목' : '새 대화', titleUpdatedTurn: titleReady ? 1 : undefined
            }] : [] };
        }
    });
    await withRoot(async (_window, render) => {
        await render(React.createElement(AgentExperience, { initialDraft: '질문' }));
        await React.act(async () => document.querySelector('[aria-label="보내기"]').click());
        assert.match(document.body.textContent, /완료된 답변/);
        assert.equal(document.querySelector('[aria-label="응답 중단"]'), null);
        assert.equal(document.querySelector('header strong').textContent, '새 대화');
        titleReady = true;
        await React.act(async () => t.mock.timers.tick(1000));
        assert.equal(document.querySelector('header strong').textContent, '생성된 제목');
    });
});

test('a late restore and a late stopped run cannot update the new conversation', async () => {
    let resolveRestore, finishOld, finishNew;
    const requests = [];
    const AgentExperience = loadExperience({
        fetchConversation: () => new Promise(resolve => { resolveRestore = resolve; }),
        streamAgent: (request, { onEvent }) => new Promise(resolve => {
            requests.push(request);
            const finish = text => {
                onEvent('content.delta', { delta: text });
                onEvent('run.completed', { status: 'completed', responseId: 'resp_done' });
                resolve();
            };
            if (requests.length === 1) finishOld = finish;
            else finishNew = finish;
        })
    });
    await withRoot(async (_window, render) => {
        await render(React.createElement(AgentExperience));
        const reset = () => document.querySelector('[aria-label="새 대화"]').click();
        const ask = () => [...document.querySelectorAll('button')]
            .find(button => promptPool.some(prompt => prompt.label === button.textContent)).click();
        await React.act(async () => reset());
        await React.act(async () => resolveRestore({ messages: [{ id: 'old-message', role: 'user', content: '이전 대화' }] }));
        assert.doesNotMatch(document.body.textContent, /이전 대화/);
        await React.act(async () => ask());
        await React.act(async () => reset());
        await React.act(async () => ask());
        await React.act(async () => finishOld('이전 답변'));
        assert.doesNotMatch(document.body.textContent, /이전 답변/);
        assert.ok(document.querySelector('[aria-label="응답 중단"]'));
        await React.act(async () => finishNew('현재 답변'));
        assert.match(document.body.textContent, /현재 답변/);
        assert.notEqual(requests[0].conversationId, requests[1].conversationId);
    });
});
