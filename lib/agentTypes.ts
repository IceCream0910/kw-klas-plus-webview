import type { AgentSearchContext } from './search/agentContext';

export interface AttachmentLabel {
    name: string;
    mimeType: string;
}

export interface AgentAttachment extends AttachmentLabel {
    dataUrl: string;
}

export interface ConversationSummary {
    id: string;
    title: string;
    updatedAt: number;
    manualTitle?: boolean;
    titleUpdatedTurn?: number;
}

export interface ConversationMessage {
    id: string;
    role: 'user' | 'assistant';
    content: string;
    createdAt: number;
    attachments?: AttachmentLabel[];
    searchContext?: AgentSearchContext | null;
}

export type AgentStatus = 'restoring' | 'idle' | 'thinking' | 'answering' | 'approval' | 'tool';
export type ToolStepState = 'running' | 'approval' | 'completed' | 'cancelled' | 'failed';
export interface AgentToolStep {
    id: string;
    name: string;
    label: string;
    state: ToolStepState;
}

export type ToolArguments = Record<string, unknown>;
export interface AgentToolRequest {
    name: string;
    callId: string;
    responseId: string;
    requiresApproval: boolean;
    arguments: ToolArguments;
}

interface AgentRunIdentity {
    assistantMessageId: string;
    userId: string;
    conversationId: string;
}

export type AgentMessageRequest = AgentRunIdentity & {
    type: 'message';
    message: string;
    messageId: string;
    searchContext?: AgentSearchContext;
    attachments: AgentAttachment[];
};

export type AgentRequest = AgentMessageRequest | (AgentRunIdentity & {
    type: 'tool_output';
    callId: string;
    previousResponseId: string;
    output: { ok: true; data: unknown } | { ok: false; error: string; cancelled?: boolean };
});

export type AgentEvents =
    | ['content.delta', { delta: string }]
    | ['tool.requested', AgentToolRequest]
    | ['run.completed', { responseId?: string }]
    | ['run.failed', { message?: string }];

export type AgentEventListener = (...event: AgentEvents) => void;
