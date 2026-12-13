import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AiAssistantPage } from './AiAssistantPage';
import { aiApi, AiAnswer, AiProviderStatus } from '../../api/aiApi';

vi.mock('../../api/aiApi', () => ({
  aiApi: { ask: vi.fn(), status: vi.fn() },
}));

const mockedAsk = vi.mocked(aiApi.ask);
const mockedStatus = vi.mocked(aiApi.status);

const READY_INTERNAL: AiProviderStatus = {
  provider: 'internal', configured: true, ready: true, model: null,
  message: 'Internal read-only AI provider is active, grounded in authorized employee data.',
};

const SUGGESTED = [
  'How many employees are currently active?',
  'Which department has the most employees?',
  'How many employees are absent today?',
  'Show pending leave requests.',
  'Give me a monthly attendance summary.',
];

function answer(text: string, provider = 'internal'): AiAnswer {
  return { answer: text, provider, generatedAt: new Date().toISOString(), sources: ['employees'], restricted: false };
}

beforeEach(() => {
  vi.clearAllMocks();
  mockedStatus.mockResolvedValue(READY_INTERNAL);
  mockedAsk.mockResolvedValue(answer('There are 12 employees currently active.'));
  Element.prototype.scrollIntoView = vi.fn();
});

describe('AiAssistantPage', () => {
  it('shows provider status and all suggested questions', async () => {
    render(<AiAssistantPage />);
    expect(await screen.findByText('provider: internal')).toBeInTheDocument();
    for (const s of SUGGESTED) expect(screen.getByText(s)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Ask' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Clear conversation' })).toBeInTheDocument();
  });

  it('provider NONE shows useful configuration message, not silently hiding it', async () => {
    mockedStatus.mockResolvedValue({
      provider: 'none', configured: false, ready: false, model: null,
      message: 'AI assistant is not configured. Set EMS_AI_PROVIDER=internal or EMS_AI_PROVIDER=gemini + GEMINI_API_KEY.',
    });
    render(<AiAssistantPage />);
    expect(await screen.findByText('provider: none')).toBeInTheDocument();
    expect(screen.getByText(/not configured/i)).toBeInTheDocument();
  });

  it('does not display provider NONE when provider is configured and working', async () => {
    mockedStatus.mockResolvedValue({
      provider: 'gemini', configured: true, ready: true, model: 'gemini-2.5-flash', message: 'Gemini AI provider is active (read-only).',
    });
    render(<AiAssistantPage />);
    expect(await screen.findByText('provider: gemini')).toBeInTheDocument();
    expect(screen.queryByText('provider: none')).not.toBeInTheDocument();
  });

  it('working question input + Ask returns AI response panel entry', async () => {
    const user = userEvent.setup();
    render(<AiAssistantPage />);
    await screen.findByText('provider: internal');

    await user.type(screen.getByLabelText('Ask a question'), 'How many employees are currently active?');
    await user.click(screen.getByRole('button', { name: 'Ask' }));

    expect(mockedAsk).toHaveBeenCalledWith('How many employees are currently active?');
    expect(await screen.findByText('There are 12 employees currently active.')).toBeInTheDocument();
    // conversation history keeps the user turn (suggested chip + user message both match)
    expect(screen.getAllByText('How many employees are currently active?').length).toBeGreaterThan(0);
    expect(screen.getAllByText('provider: internal').length).toBeGreaterThan(0);
  }, 15000);

  it('suggested question buttons submit the question', async () => {
    const user = userEvent.setup();
    render(<AiAssistantPage />);
    await screen.findByText('provider: internal');

    await user.click(screen.getByText('Show pending leave requests.'));
    expect(mockedAsk).toHaveBeenCalledWith('Show pending leave requests.');
  });

  it('shows loading indicator while waiting', async () => {
    let resolveAsk!: (a: AiAnswer) => void;
    mockedAsk.mockReturnValue(new Promise((res) => { resolveAsk = res; }));
    const user = userEvent.setup();
    render(<AiAssistantPage />);
    await screen.findByText('provider: internal');

    await user.type(screen.getByLabelText('Ask a question'), 'test');
    await user.click(screen.getByRole('button', { name: 'Ask' }));

    expect(screen.getAllByText(/Thinking/).length).toBeGreaterThan(0);
    expect(screen.getByRole('button', { name: /Thinking/ })).toBeDisabled();

    resolveAsk(answer('done'));
    expect(await screen.findByText('done')).toBeInTheDocument();
    await waitFor(() => expect(screen.queryByRole('button', { name: /Thinking/ })).not.toBeInTheDocument());
  });

  it('error messages are displayed', async () => {
    mockedAsk.mockRejectedValue(new Error('AI provider could not answer right now'));
    const user = userEvent.setup();
    render(<AiAssistantPage />);
    await screen.findByText('provider: internal');

    await user.type(screen.getByLabelText('Ask a question'), 'test');
    await user.click(screen.getByRole('button', { name: 'Ask' }));

    expect(await screen.findByText(/AI provider could not answer right now/)).toBeInTheDocument();
  });

  it('conversation history accumulates and Clear conversation resets it', async () => {
    const user = userEvent.setup();
    render(<AiAssistantPage />);
    await screen.findByText('provider: internal');

    await user.type(screen.getByLabelText('Ask a question'), 'first question');
    await user.click(screen.getByRole('button', { name: 'Ask' }));
    await screen.findByText('There are 12 employees currently active.');

    await user.type(screen.getByLabelText('Ask a question'), 'second question');
    await user.click(screen.getByRole('button', { name: 'Ask' }));
    await waitFor(() => expect(mockedAsk).toHaveBeenCalledTimes(2));

    expect(screen.getByText('first question')).toBeInTheDocument();
    expect(screen.getByText('second question')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Clear conversation' }));
    expect(screen.queryByText('first question')).not.toBeInTheDocument();
    expect(screen.queryByText('There are 12 employees currently active.')).not.toBeInTheDocument();
  }, 15000);

  it('input is not sent when blank', async () => {
    render(<AiAssistantPage />);
    await screen.findByText('provider: internal');
    expect(screen.getByRole('button', { name: 'Ask' })).toBeDisabled();
    expect(mockedAsk).not.toHaveBeenCalled();
  });
});

