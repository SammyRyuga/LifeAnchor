import { api, byId, post, showTimestamp } from './shared.js';

const mic = byId('mic');
const cancelRecordingButton = byId('cancel-recording');
const micStatus = byId('mic-status');
const voiceStatus = byId('voice-status');
const typeToggle = byId('type-toggle');
const typeForm = byId('type-form');
const typeSubmit = byId('type-submit');
const questionInput = byId('question');
const answerCard = byId('answer-card');
const transcript = byId('transcript');
const answer = byId('answer');
const answerAnnouncement = byId('answer-announcement');
const consent = byId('consent');
const share = byId('share');
const decline = byId('decline');
const shareStatus = byId('share-status');
const replay = byId('replay');
const audioStatus = byId('audio-status');
const speakReplies = byId('speak-replies');

let ready = false;
let speechState = 'loading';
let mode = 'idle';
let recorder;
let recordingTimer;
let discarded = false;
let audioContext;
let audioReady;
let playbackRequest;
let playing;
let latestAnswer;

const micAvailable = Boolean(navigator.mediaDevices?.getUserMedia && window.MediaRecorder);
const voiceMessages = {
  loading: 'Voice is warming up. You can type a question now.',
  unavailable: 'Local voice is unavailable. You can type while Life Anchor reconnects.',
  ready: 'Voice is ready. Ask in English.',
};

function setMode(next) {
  mode = next;
  mic.disabled = !ready && next !== 'recording';
  mic.setAttribute('aria-disabled', String(['requesting', 'processing', 'sharing'].includes(next)));
  mic.textContent = next === 'recording' ? 'Finish speaking' : 'Ask aloud';
  cancelRecordingButton.hidden = next !== 'recording';
  typeSubmit.disabled = next !== 'idle';
  share.disabled = next !== 'idle';
  decline.disabled = next !== 'idle';
}

async function checkSpeech() {
  if (!micAvailable) {
    voiceStatus.textContent = 'This browser can’t record here. You can type your question.';
    return;
  }
  let state;
  try {
    const response = await api('speech-status', { signal: AbortSignal.timeout(3000) });
    ({ state } = await response.json());
  } catch {
    state = 'unavailable';
  }
  setSpeechState(state);
  setTimeout(checkSpeech, ready ? 3000 : 1000);
}

function setSpeechState(state) {
  if (state === speechState) return;
  speechState = state;
  ready = state === 'ready';
  voiceStatus.textContent = voiceMessages[state];
  setMode(mode);
}

function unlockAudio() {
  try {
    audioContext ??= new AudioContext();
    audioReady = audioContext.resume().catch(() => {});
  } catch {
    // The written answer remains available when browser audio is unsupported.
  }
}

function stopPlayback() {
  playbackRequest?.abort();
  playbackRequest = undefined;
  if (playing) {
    playing.onended = null;
    playing.stop();
    playing = undefined;
  }
  audioStatus.textContent = '';
}

async function speak(message) {
  stopPlayback();
  const request = new AbortController();
  playbackRequest = request;
  audioStatus.textContent = 'Preparing audio…';
  try {
    await audioReady;
    if (request.signal.aborted) return;
    if (audioContext?.state !== 'running') throw new Error('Audio is paused.');
    const response = await post('playback', { message }, { signal: request.signal });
    const audio = await audioContext.decodeAudioData(await response.arrayBuffer());
    if (request.signal.aborted) return;
    const source = audioContext.createBufferSource();
    source.buffer = audio;
    source.connect(audioContext.destination);
    source.onended = () => {
      playing = undefined;
      audioStatus.textContent = 'Playback finished.';
    };
    playing = source;
    source.start();
    audioStatus.textContent = 'Speaking…';
  } catch {
    if (!request.signal.aborted) {
      audioStatus.textContent = 'Couldn’t play audio. Try Listen again.';
    }
  }
}

function showAnswer(result, question, play = true) {
  latestAnswer = result;
  answerCard.dataset.kind = result.kind;
  answerCard.hidden = false;
  transcript.hidden = !question;
  transcript.textContent = question ? `You asked: ${question}` : '';
  answer.textContent = result.message;
  byId('answer-title').textContent = {
    unknown: 'No lunch record',
    pending: 'Asked Priya',
    sent: 'Asked Priya',
    recorded: 'Lunch recorded',
    unconfirmed: 'Lunch unconfirmed',
    declined: 'Question kept private',
  }[result.kind] || 'Life Anchor’s answer';
  consent.hidden = result.kind !== 'unknown';
  shareStatus.textContent = '';
  byId('source').hidden = !result.source;
  if (result.source) {
    const attribution = result.kind === 'recorded' ? 'Reported by' : 'Reply from';
    byId('source-name').textContent = `${attribution} ${result.source.recordedBy}`;
    showTimestamp(byId('source-time'), result.source.recordedAt);
  }
  if (play) {
    answerAnnouncement.textContent = result.message;
    if (speakReplies.checked) void speak(result.message);
  }
}

async function restoreLunch() {
  try {
    const { result } = await (await api('lunch')).json();
    if (result && mode === 'idle' && !latestAnswer) showAnswer(result, '', false);
  } catch {
    // The next question still checks for a saved reply.
  }
}

function showTypeForm(visible) {
  typeForm.hidden = !visible;
  typeToggle.setAttribute('aria-expanded', String(visible));
  if (visible) questionInput.focus();
}

function finishRecording() {
  if (recorder?.state === 'recording') {
    setMode('processing');
    micStatus.textContent = 'Transcribing on this computer…';
    recorder.stop();
  }
}

function cancelRecording() {
  if (mode !== 'recording' || recorder?.state !== 'recording') return;
  discarded = true;
  setMode('processing');
  recorder.stop();
}

async function startRecording() {
  unlockAudio();
  stopPlayback();
  setMode('requesting');
  micStatus.textContent = 'Waiting for microphone access…';
  let stream;
  try {
    stream = await navigator.mediaDevices.getUserMedia({ audio: true });
    const capture = new MediaRecorder(stream);
    recorder = capture;
    discarded = false;
    const chunks = [];
    let failed = false;
    capture.ondataavailable = (event) => {
      if (event.data.size) chunks.push(event.data);
    };
    capture.onerror = () => { failed = true; };
    capture.onstop = async () => {
      clearTimeout(recordingTimer);
      stream.getTracks().forEach((track) => track.stop());
      recorder = undefined;
      if (discarded) {
        setMode('idle');
        micStatus.textContent = 'Recording canceled.';
        mic.focus();
        return;
      }
      try {
        if (failed) throw new Error('The microphone stopped recording. Try again.');
        const audio = new Blob(chunks, { type: capture.mimeType || 'audio/webm' });
        const response = await api('voice', { method: 'POST', body: audio });
        const result = await response.json();
        showAnswer(result, result.transcript);
        micStatus.textContent = '';
      } catch (error) {
        if (error.status === 503) setSpeechState('unavailable');
        micStatus.textContent = error.status === 503 ? '' : error.message;
      } finally {
        setMode('idle');
      }
    };
    capture.start();
    recordingTimer = setTimeout(finishRecording, 12_000);
    setMode('recording');
    micStatus.textContent = 'Listening… tap Finish speaking when you’re done.';
  } catch (error) {
    stream?.getTracks().forEach((track) => track.stop());
    recorder = undefined;
    setMode('idle');
    micStatus.textContent = error.name === 'NotAllowedError' || error.name === 'SecurityError'
      ? 'Microphone access was denied. Allow access in your browser or type your question.'
      : 'The microphone isn’t available. Check your device or type your question.';
    showTypeForm(true);
  }
}

mic.addEventListener('click', () => {
  if (mode === 'recording') finishRecording();
  else if (mode === 'idle') void startRecording();
});
cancelRecordingButton.addEventListener('click', cancelRecording);
document.addEventListener('keydown', (event) => {
  if (event.key === 'Escape') cancelRecording();
});

function focusQuestionControl() {
  (ready ? mic : typeToggle).focus();
}

typeToggle.addEventListener('click', () => showTypeForm(typeForm.hidden));
typeForm.addEventListener('submit', async (event) => {
  event.preventDefault();
  if (mode !== 'idle') return;
  unlockAudio();
  stopPlayback();
  setMode('processing');
  const text = questionInput.value.trim();
  try {
    const response = await post('question', { text });
    showAnswer(await response.json(), text);
    showTypeForm(false);
    typeToggle.focus();
  } catch (error) {
    micStatus.textContent = error.message;
  } finally {
    setMode('idle');
  }
});

share.addEventListener('click', async () => {
  if (mode !== 'idle' || latestAnswer?.kind !== 'unknown') return;
  unlockAudio();
  setMode('sharing');
  try {
    await post('request', { consent: true, day: latestAnswer.day });
    showAnswer({ kind: 'sent', message: 'I’ve asked Priya. Ask me again after she replies.' });
    focusQuestionControl();
  } catch (error) {
    shareStatus.textContent = error.message;
  } finally {
    setMode('idle');
  }
});

decline.addEventListener('click', () => {
  unlockAudio();
  showAnswer({ kind: 'declined', message: 'Okay. Your question wasn’t shared.' });
  focusQuestionControl();
});

replay.addEventListener('click', () => {
  unlockAudio();
  if (latestAnswer) void speak(latestAnswer.message);
});

try {
  speakReplies.checked = sessionStorage.getItem('lifeanchor-speak-replies') !== 'off';
} catch {
  // The control still works for the current page when browser storage is blocked.
}
speakReplies.addEventListener('change', () => {
  if (!speakReplies.checked) stopPlayback();
  try {
    sessionStorage.setItem('lifeanchor-speak-replies', speakReplies.checked ? 'on' : 'off');
  } catch {
    // Storage is optional for this preference.
  }
});

void checkSpeech();
void restoreLunch();
