import type { ChangeEventHandler, CompositionEvent, ReactNode } from 'react';
import type { AgentSearchContext } from '../../lib/search/agentContext';
import { forwardRef, useLayoutEffect, useRef, useState } from 'react';
import IonIcon from '@reacticons/ionicons';
import { BorderBeam } from 'border-beam';
import { useReducedMotion } from 'framer-motion';
import styles from './AgentComposer.module.css';
import SearchContextCard from './SearchContextCard';

export type ComposerMode = 'agent' | 'search';

export interface ComposerAttachment {
    id: string;
    name: string;
    mimeType?: string;
}

export interface AgentComposerProps {
    mode?: ComposerMode;
    value?: string;
    onChange?: (value: string) => void;
    onSubmit?: (text?: string) => void;
    disabled?: boolean;
    status?: string;
    attachments?: readonly ComposerAttachment[];
    searchContext?: AgentSearchContext | null;
    onRemoveContext?: () => void;
    onAddAttachments?: ChangeEventHandler<HTMLInputElement>;
    onRemoveAttachment?: (id: string) => void;
    onStop?: () => void;
    attachmentError?: string;
    onCompositionStart?: (event: CompositionEvent<HTMLTextAreaElement>) => void;
    onCompositionEnd?: (event?: CompositionEvent<HTMLTextAreaElement>) => void;
    suggestion?: ReactNode;
    conversationId?: string | null;
}

const ACCEPTED_FILES = 'image/*,.pdf,.txt,.md,.csv,.json,.docx';

const AgentComposer = forwardRef<HTMLTextAreaElement, AgentComposerProps>(function AgentComposer({ mode = 'agent', value = '', onChange, onSubmit, disabled = false, status = 'idle',
    attachments = [], searchContext, onRemoveContext, onAddAttachments, onRemoveAttachment, onStop, attachmentError = '', onCompositionStart, onCompositionEnd, suggestion, conversationId }, ref) {
    const files = useRef<HTMLInputElement | null>(null), composing = useRef(false);
    const submitAfterComposition = useRef(false), compositionTimer = useRef<ReturnType<typeof setTimeout> | null>(null);
    const discardedComposition = useRef<'composing' | 'committing' | null>(null), discardTimer = useRef<ReturnType<typeof setTimeout> | null>(null);
    const committedHandlers = useRef<Pick<AgentComposerProps, 'onCompositionEnd'> & { send: (textarea: HTMLTextAreaElement) => void } | null>(null);
    const [inputValue, setInputValue] = useState(value);
    const [agentComposing, setAgentComposing] = useState(false);
    const reducedMotion = useReducedMotion(), agent = mode === 'agent';
    const stopping = agent && !['idle', 'restoring', 'approval'].includes(status);
    const hasContext = agent && Boolean(searchContext?.references?.length);
    const send = (textarea?: HTMLTextAreaElement | null) => {
        if (disabled) return;
        if (!agent) {
            if (value.trim()) onSubmit?.();
            return;
        }
        const text = textarea!.value;
        if (text.trim() || attachments.length || hasContext) onSubmit?.(text);
    };
    const ignoreCompositionCommit = () => {
        discardedComposition.current = 'committing';
        clearTimeout(discardTimer.current ?? undefined);
        discardTimer.current = setTimeout(() => {
            if (discardedComposition.current === 'committing') discardedComposition.current = null;
        }, 0);
    };
    useLayoutEffect(() => {
        committedHandlers.current = { send, onCompositionEnd };
    });
    useLayoutEffect(() => {
        if (composing.current || compositionTimer.current !== null) {
            if (composing.current) {
                discardedComposition.current = 'composing';
                committedHandlers.current!.onCompositionEnd?.();
            } else {
                ignoreCompositionCommit();
            }
            composing.current = false;
            setAgentComposing(false);
        }
        clearTimeout(compositionTimer.current ?? undefined);
        compositionTimer.current = null;
        submitAfterComposition.current = false;
    }, [mode, disabled, conversationId]);
    useLayoutEffect(() => () => {
        clearTimeout(compositionTimer.current ?? undefined);
        clearTimeout(discardTimer.current ?? undefined);
    }, []);
    useLayoutEffect(() => {
        if (composing.current) return;
        const next = agent ? value : value.replace(/[\r\n]+/g, ' ');
        setInputValue(next);
        if (next !== value) onChange?.(next);
    }, [value, agent, disabled, conversationId, onChange]);
    return <div className={styles.dock} data-mode={mode} data-has-value={Boolean(inputValue)}>
        {suggestion}
        <BorderBeam className={styles.beam} size="md" colorVariant="colorful" theme="auto" strength={0.72} duration={5.4} borderRadius={30} active={agent && !reducedMotion}>
            <form className={styles.composer} onSubmit={event => {
                event.preventDefault();
                if (disabled) return;
                const textarea = event.currentTarget.querySelector('textarea');
                if (agent && (composing.current || compositionTimer.current !== null)) {
                    submitAfterComposition.current = true;
                    if (composing.current) textarea!.blur();
                    return;
                }
                send(textarea);
            }}>
                {agent && <SearchContextCard context={searchContext} onRemove={onRemoveContext} disabled={disabled} />}
                {agent && attachments.length > 0 && <div className={styles.attachments}>{attachments.map(file => <div className={styles.file} key={file.id}>
                    <IonIcon name={file.mimeType?.startsWith('image/') ? 'image-outline' : 'document-text-outline'} aria-hidden="true" />
                    <span>{file.name}</span><button type="button" onClick={() => onRemoveAttachment?.(file.id)} aria-label={`${file.name} 첨부 제거`}><IonIcon name="close" aria-hidden="true" /></button>
                </div>)}</div>}
                <div className={styles.inputRow}>
                    <span className={styles.searchIcon} aria-hidden="true"><IonIcon name="search-outline" className="tw:relative tw:top-[2px]" /></span>
                    <textarea ref={ref} id="klas-search-query" aria-label={agent ? '메시지' : '검색어'} value={inputValue} rows={1}
                        maxLength={agent ? 4000 : 200} autoComplete="off" enterKeyHint={agent ? 'send' : 'search'} disabled={disabled}
                        placeholder={agent ? status === 'approval' ? '먼저 변경 작업을 확인해 주세요' : '무엇이든 요청하세요' : '무엇을 찾으세요?'}
                        onChange={event => {
                            const discarded = discardedComposition.current;
                            const { inputType, isComposing } = event.nativeEvent as InputEvent;
                            if (discarded && (discarded === 'committing' || isComposing || /composition/i.test(inputType ?? ''))) {
                                event.currentTarget.value = inputValue;
                                return;
                            }
                            const next = agent ? event.target.value : event.target.value.replace(/[\r\n]+/g, ' ');
                            setInputValue(next);
                            if (!agent || !composing.current) onChange?.(next);
                        }}
                        onCompositionStart={event => {
                            discardedComposition.current = null;
                            composing.current = true;
                            if (agent) setAgentComposing(true);
                            onCompositionStart?.(event);
                        }}
                        onCompositionEnd={event => {
                            const textarea = event.currentTarget;
                            if (discardedComposition.current) {
                                textarea.value = inputValue;
                                // Ignore the discarded composition's final input as well as its end event.
                                ignoreCompositionCommit();
                                return;
                            }
                            composing.current = false;
                            const next = agent ? textarea.value : textarea.value.replace(/[\r\n]+/g, ' ');
                            setInputValue(next);
                            onChange?.(next);
                            onCompositionEnd?.(event);
                            if (agent) {
                                setAgentComposing(false);
                                clearTimeout(compositionTimer.current ?? undefined);
                                // Some IMEs deliver the final input event after compositionend.
                                compositionTimer.current = setTimeout(() => {
                                    compositionTimer.current = null;
                                    if (!submitAfterComposition.current || composing.current) return;
                                    submitAfterComposition.current = false;
                                    committedHandlers.current!.send(textarea);
                                }, 0);
                            }
                        }}
                        onBlur={() => { if (!agent && composing.current) { composing.current = false; onCompositionEnd?.(); send(); } }}
                        onKeyDown={event => {
                            if (event.key === 'Enter' && (!agent || !event.shiftKey) && !event.nativeEvent.isComposing && event.nativeEvent.keyCode !== 229 && !composing.current) {
                                event.preventDefault();
                                if (agent && compositionTimer.current !== null) return;
                                const textarea = event.currentTarget;
                                send(textarea);
                                textarea.blur();
                            }
                        }} />
                </div>
                <div className={styles.actions}>
                    <div className={styles.attachmentAction} aria-hidden={!agent}>
                        <input ref={files} type="file" multiple accept={ACCEPTED_FILES} onChange={onAddAttachments} hidden />
                        <button type="button" tabIndex={agent ? 0 : -1} disabled={!agent || disabled || attachments.length >= 3} onClick={() => files.current?.click()} aria-label="파일 첨부"><IonIcon name="attach" aria-hidden="true" /></button>
                    </div>
                    {!agent && inputValue && <button className={styles.clear} type="button" disabled={disabled} aria-label="검색어 모두 지우기"
                        onPointerDown={event => event.preventDefault()}
                        onClick={event => {
                            composing.current = false;
                            setInputValue('');
                            onChange?.('');
                            onCompositionEnd?.();
                            event.currentTarget.form?.querySelector('textarea')?.focus({ preventScroll: true });
                        }}><IonIcon name="close-outline" aria-hidden="true" /></button>}
                    {stopping ? <button className={styles.send} type="button" onClick={onStop} aria-label="응답 중단"><IonIcon name="stop" aria-hidden="true" /></button>
                        : <button className={styles.send} type="submit" disabled={disabled || (agent ? !inputValue.trim() && !agentComposing && !attachments.length && !hasContext : !value.trim())} aria-label={agent ? '보내기' : '검색 실행'}><IonIcon name="arrow-up" aria-hidden="true" /></button>}
                </div>
            </form>
        </BorderBeam>
        {agent && attachmentError && <p className={styles.error} role="alert">{attachmentError}</p>}
        {agent && <p className={styles.disclaimer}>AI가 생성한 답변은 정확하지 않을 수 있어요.</p>}
    </div>;
});

export default AgentComposer;
