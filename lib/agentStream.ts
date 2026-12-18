import type { AgentEventListener, AgentEvents, AgentRequest, ConversationMessage, ConversationSummary } from './agentTypes';
import { AGENT_API_URL } from './agentConfig';
import { isDemoSession } from './core/demoSession';

export async function streamAgent(request: AgentRequest, { signal, onEvent }: { signal?: AbortSignal; onEvent: AgentEventListener }) {
    if (isDemoSession()) {
        signal?.throwIfAborted();
        onEvent('content.delta', { delta: '데모 학습 도우미예요. 시간표에서 수업을 선택해 공지·과제·강의를 살펴보고, 캘린더에서 일정을 추가하거나 수정해 보세요. 이 답변은 서버 연결 없이 제공하는 예시예요.' });
        onEvent('run.completed', { responseId: 'demo-response' });
        return;
    }
    if (!AGENT_API_URL) throw new Error('Agent API 주소가 설정되지 않았습니다.');
    const response = await fetch(`${AGENT_API_URL}/v1/agent/stream`, {
        method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(request), signal
    });
    if (!response.ok || !response.body) {
        const detail = await response.text();
        throw new Error(detail || `Agent API request failed (${response.status})`);
    }
    const reader = response.body.getReader();
    const decoder = new TextDecoder();
    let buffer = '';
    try {
        while (true) {
            const { value, done } = await reader.read();
            if (value) buffer += decoder.decode(value, { stream: !done });
            const blocks = buffer.split(/\r?\n\r?\n/);
            buffer = blocks.pop() || '';
            blocks.forEach((block) => dispatchBlock(block, onEvent));
            if (done) {
                if (buffer.trim()) dispatchBlock(buffer, onEvent);
                break;
            }
        }
    } finally { reader.releaseLock(); }
}

export async function fetchConversation(conversationId: string, userId: string, signal?: AbortSignal): Promise<{ messages: ConversationMessage[]; latestResponseId: string | null }> {
    if (isDemoSession()) return { messages: [], latestResponseId: null };
    if (!AGENT_API_URL) return { messages: [], latestResponseId: null };
    const response = await fetch(`${AGENT_API_URL}/v1/conversations/${encodeURIComponent(conversationId)}?userId=${encodeURIComponent(userId)}`, { signal });
    if (response.status === 404) return { messages: [], latestResponseId: null };
    if (!response.ok) throw new Error(`대화를 불러오지 못했습니다 (${response.status}).`);
    return response.json();
}

export async function fetchConversations(userId: string, signal?: AbortSignal): Promise<{ conversations: ConversationSummary[] }> {
    if (isDemoSession()) return { conversations: [] };
    if (!AGENT_API_URL) return { conversations: [] };
    const response = await fetch(`${AGENT_API_URL}/v1/conversations?userId=${encodeURIComponent(userId)}`, { signal });
    if (response.status === 404) return { conversations: [] };
    if (!response.ok) throw new Error(`대화 목록을 불러오지 못했습니다 (${response.status}).`);
    return response.json();
}

export async function renameConversation(conversationId: string, userId: string, title: string): Promise<{ success: boolean }> {
    if (isDemoSession()) return { success: true };
    if (!AGENT_API_URL) throw new Error('Agent API 주소가 설정되지 않았습니다.');
    const response = await fetch(`${AGENT_API_URL}/v1/conversations/${encodeURIComponent(conversationId)}`, {
        method: 'PATCH',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ userId, title })
    });
    if (!response.ok) throw new Error(`대화 이름을 변경하지 못했습니다 (${response.status}).`);
    return response.json();
}

export async function deleteConversation(conversationId: string, userId: string): Promise<{ success: boolean }> {
    if (isDemoSession()) return { success: true };
    if (!AGENT_API_URL) throw new Error('Agent API 주소가 설정되지 않았습니다.');
    const response = await fetch(`${AGENT_API_URL}/v1/conversations/${encodeURIComponent(conversationId)}?userId=${encodeURIComponent(userId)}`, {
        method: 'DELETE'
    });
    if (!response.ok) throw new Error(`대화를 삭제하지 못했습니다 (${response.status}).`);
    return response.json();
}

function dispatchBlock(block: string, onEvent: AgentEventListener) {
    let event = 'message';
    const data: string[] = [];
    block.split(/\r?\n/).forEach((line) => {
        if (line.startsWith('event:')) event = line.slice(6).trim();
        if (line.startsWith('data:')) data.push(line.slice(5).trimStart());
    });
    if (data.length) onEvent(...([event, JSON.parse(data.join('\n'))] as AgentEvents));
}
