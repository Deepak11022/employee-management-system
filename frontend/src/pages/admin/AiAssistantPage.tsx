import {
  Alert, Box, Button, Chip, CircularProgress, Divider, Paper, TextField, Typography,
} from '@mui/material';
import SendIcon from '@mui/icons-material/Send';
import DeleteOutlineIcon from '@mui/icons-material/DeleteOutline';
import SmartToyIcon from '@mui/icons-material/SmartToy';
import { useCallback, useEffect, useRef, useState } from 'react';
import { PageHeader } from '../../components/dashboard/PageHeader';
import { ErrorAlert } from '../../components/feedback/ErrorAlert';
import { aiApi, AiAnswer, AiProviderStatus } from '../../api/aiApi';
import { toApiError } from '../../api/client';

const SUGGESTIONS = [
  'How many employees are currently active?',
  'Which department has the most employees?',
  'How many employees are absent today?',
  'Show pending leave requests.',
  'Give me a monthly attendance summary.',
];

interface ChatMessage {
  id: string;
  role: 'user' | 'assistant';
  content: string;
  timestamp: string;
  provider?: string;
  sources?: string[];
  restricted?: boolean;
}

let messageSeq = 0;
function nextId(): string { messageSeq += 1; return `m${Date.now()}-${messageSeq}`; }

function providerColor(provider: string | undefined): 'default' | 'primary' | 'success' | 'warning' | 'info' {
  switch ((provider ?? '').toLowerCase()) {
    case 'gemini': return 'primary';
    case 'internal': return 'success';
    case 'none': return 'warning';
    default: return 'default';
  }
}

export function AiAssistantPage() {
  const [question, setQuestion] = useState('');
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [providerStatus, setProviderStatus] = useState<AiProviderStatus | null>(null);
  const [statusLoading, setStatusLoading] = useState(true);
  const [statusError, setStatusError] = useState<string | null>(null);
  const conversationEndRef = useRef<HTMLDivElement | null>(null);

  // Fetch provider status on mount.
  useEffect(() => {
    let active = true;
    setStatusLoading(true);
    aiApi.status()
      .then((s) => { if (active) { setProviderStatus(s); setStatusError(null); } })
      .catch((e) => { if (active) { setStatusError(toApiError(e).message); } })
      .finally(() => { if (active) setStatusLoading(false); });
    return () => { active = false; };
  }, []);

  // Keep conversation scrolled to latest.
  useEffect(() => {
    conversationEndRef.current?.scrollIntoView({ behavior: 'smooth', block: 'end' });
  }, [messages, loading]);

  const provider = providerStatus?.provider?.toLowerCase() ?? (providerStatus ? 'none' : '…');
  const providerUnavailable = providerStatus != null && !providerStatus.ready;
  const providerNone = provider === 'none';

  const ask = useCallback(async (q: string) => {
    const trimmed = q.trim();
    if (!trimmed || loading) return;
    const userMessage: ChatMessage = {
      id: nextId(), role: 'user', content: trimmed, timestamp: new Date().toISOString(),
    };
    setMessages((m) => [...m, userMessage]);
    setQuestion('');
    setLoading(true);
    setError(null);
    try {
      const answer: AiAnswer = await aiApi.ask(trimmed);
      setMessages((m) => [...m, {
        id: nextId(), role: 'assistant', content: answer.answer, timestamp: answer.generatedAt || new Date().toISOString(),
        provider: answer.provider, sources: answer.sources ?? [], restricted: answer.restricted,
      }]);
    } catch (e) {
      setError(toApiError(e).message);
    } finally {
      setLoading(false);
    }
  }, [loading]);

  function clearConversation() {
    setMessages([]);
    setError(null);
  }

  return (
    <Box sx={{ width: '100%', maxWidth: 1100, mx: 'auto', px: { xs: 1, sm: 0 } }}>
      <PageHeader title="AI Assistant" subtitle="Read-only assistant grounded in data you're authorized to see" />

      {/* ---------------- provider status ---------------- */}
      <Paper elevation={0} sx={{ p: { xs: 2, sm: 3 }, border: '1px solid', borderColor: 'divider', mb: 2 }}>
        <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap', alignItems: 'center', mb: providerUnavailable ? 1 : 0 }}>
          <SmartToyIcon fontSize="small" />
          <Chip
            size="small"
            label={statusLoading ? 'provider: checking…' : `provider: ${provider}`}
            color={statusLoading ? 'default' : providerColor(provider)}
          />
          {providerStatus?.configured && (
            <Chip size="small" variant="outlined" label={providerStatus.ready ? 'ready' : 'not ready'} />
          )}
          {providerStatus?.model && <Chip size="small" variant="outlined" label={`model: ${providerStatus.model}`} />}
          {!providerNone && !statusLoading && providerStatus?.ready && (
            <Chip size="small" color="success" variant="outlined" label="AI active" />
          )}
        </Box>
        {statusError && <Alert severity="warning" sx={{ mt: 1 }}>Could not check AI provider status: {statusError}</Alert>}
        {!statusError && providerUnavailable && providerStatus && (
          <Alert severity={providerNone ? 'info' : 'warning'} sx={{ mt: 1 }}>
            {providerStatus.message ||
              (providerNone
                ? 'AI assistant is not configured. Set EMS_AI_PROVIDER=internal or EMS_AI_PROVIDER=gemini (and GEMINI_API_KEY for Gemini).'
                : `Provider "${provider}" is not ready.`)}
          </Alert>
        )}
        {providerStatus?.ready && providerStatus.message && !statusError && (
          <Typography variant="caption" color="text.secondary" sx={{ display: 'block', mt: 1 }}>
            {providerStatus.message}
          </Typography>
        )}
      </Paper>

      {/* ---------------- suggested questions ---------------- */}
      <Paper elevation={0} sx={{ p: { xs: 2, sm: 3 }, border: '1px solid', borderColor: 'divider', mb: 2 }}>
        <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1 }}>
          {SUGGESTIONS.map((s) => (
            <Chip
              key={s}
              label={s}
              size="small"
              color="primary"
              variant="outlined"
              clickable
              disabled={loading}
              onClick={() => { void ask(s); }}
              sx={{ height: 'auto', py: 0.5, '& .MuiChip-label': { whiteSpace: 'normal' }, maxWidth: '100%' }}
            />
          ))}
        </Box>
      </Paper>

      {/* ---------------- conversation ---------------- */}
      <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', mb: 2, overflow: 'hidden' }}>
        <Box sx={{ p: 1.5, display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
          <Typography variant="subtitle2">Conversation</Typography>
          <Button size="small" startIcon={<DeleteOutlineIcon />} onClick={clearConversation} disabled={messages.length === 0 && !error}>
            Clear conversation
          </Button>
        </Box>
        <Divider />
        <Box
          role="log"
          aria-live="polite"
          sx={{ p: { xs: 1.5, sm: 2 }, maxHeight: 480, minHeight: 160, overflowY: 'auto' }}
        >
          {messages.length === 0 && !loading && (
            <Box sx={{ textAlign: 'center', color: 'text.secondary', py: 4 }}>
              <SmartToyIcon sx={{ fontSize: 40, opacity: 0.4 }} />
              <Typography variant="body2" sx={{ mt: 1 }}>
                Ask a question or pick a suggestion above. Answers use only data you're authorized to see.
              </Typography>
            </Box>
          )}
          {messages.map((m) => (
            <Box key={m.id} sx={{ display: 'flex', justifyContent: m.role === 'user' ? 'flex-end' : 'flex-start', mb: 1.5 }}>
              <Paper
                variant="outlined"
                sx={{
                  p: 1.5,
                  maxWidth: { xs: '92%', sm: '80%' },
                  bgcolor: m.role === 'user' ? 'primary.main' : 'background.paper',
                  color: m.role === 'user' ? 'primary.contrastText' : 'text.primary',
                  borderColor: m.role === 'user' ? 'primary.main' : 'divider',
                  overflowWrap: 'break-word',
                  wordBreak: 'break-word',
                }}
              >
                {m.role === 'assistant' && (
                  <Box sx={{ display: 'flex', gap: 0.5, mb: 0.75, flexWrap: 'wrap' }}>
                    <Chip size="small" label={`provider: ${m.provider ?? 'unknown'}`} sx={{ height: 20 }} />
                    {m.restricted && <Chip size="small" color="warning" label="restricted" sx={{ height: 20 }} />}
                    {(m.sources ?? []).map((s) => <Chip key={s} size="small" variant="outlined" label={s} sx={{ height: 20 }} />)}
                  </Box>
                )}
                <Typography component="pre" sx={{ whiteSpace: 'pre-wrap', fontFamily: 'inherit', m: 0, fontSize: '0.9rem' }}>
                  {m.content}
                </Typography>
              </Paper>
            </Box>
          ))}
          {loading && (
            <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.5, color: 'text.secondary', py: 1 }} aria-label="AI is thinking">
              <CircularProgress size={18} />
              <Typography variant="body2">Thinking…</Typography>
            </Box>
          )}
          <div ref={conversationEndRef} />
        </Box>
      </Paper>

      {/* ---------------- input ---------------- */}
      {error && <ErrorAlert message={error} title="AI request failed" />}
      <Paper elevation={0} sx={{ p: { xs: 1.5, sm: 2 }, border: '1px solid', borderColor: 'divider' }}>
        <Box
          component="form"
          onSubmit={(e) => { e.preventDefault(); void ask(question); }}
          sx={{ display: 'flex', gap: 1, flexDirection: { xs: 'column', sm: 'row' }, alignItems: { sm: 'flex-end' } }}
        >
          <TextField
            fullWidth
            multiline
            maxRows={4}
            label="Ask a question"
            value={question}
            onChange={(e) => setQuestion(e.target.value.slice(0, 2000))}
            placeholder="How many employees are currently active?"
            disabled={loading}
            inputProps={{ maxLength: 2000 }}
            helperText={`${question.length}/2000`}
            onKeyDown={(e) => {
              if (e.key === 'Enter' && !e.shiftKey) { e.preventDefault(); void ask(question); }
            }}
          />
          <Button
            type="submit"
            variant="contained"
            startIcon={loading ? <CircularProgress size={16} color="inherit" /> : <SendIcon />}
            disabled={loading || !question.trim()}
            sx={{ minWidth: { sm: 110 }, whiteSpace: 'nowrap' }}
          >
            {loading ? 'Thinking…' : 'Ask'}
          </Button>
        </Box>
      </Paper>
    </Box>
  );
}
