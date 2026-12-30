package ai.learnharness.android;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Set;

final class AndroidSpeech implements AutoCloseable {
    interface Result { void send(String id, String status, String value); }

    private final Context context;
    private final Result speakResult;
    private final Result dictateResult;
    private final Handler main = new Handler(Looper.getMainLooper());
    private TextToSpeech engine;
    private boolean engineReady;
    private String reading;
    private SpeechRecognizer recognizer;
    private String listening;

    AndroidSpeech(Context context, Result speakResult, Result dictateResult) {
        this.context = context;
        this.speakResult = speakResult;
        this.dictateResult = dictateResult;
    }

    void read(String id, String text) {
        stopReading();
        reading = id;
        if (engine == null) {
            engine = new TextToSpeech(context, status -> main.post(() -> {
                if (engine == null) return;
                if (status != TextToSpeech.SUCCESS) {
                    engine.shutdown();
                    engine = null;
                    failReading("No Android reading voice is available.");
                    return;
                }
                engineReady = true;
                if (id.equals(reading)) speak(id, text);
            }));
        } else if (engineReady) {
            speak(id, text);
        } else {
            failReading("The Android voice is starting. Try again in a moment.");
        }
    }

    private void speak(String id, String text) {
        Voice voice = engine.getVoice();
        if (voice == null || voice.isNetworkConnectionRequired()) {
            Set<Voice> voices = engine.getVoices();
            String language = Locale.getDefault().getLanguage();
            voice = voices == null ? null : voices.stream()
                .filter(item -> !item.isNetworkConnectionRequired() && item.getLocale().getLanguage().equals(language))
                .findFirst().orElse(null);
        }
        if (voice == null || engine.setVoice(voice) != TextToSpeech.SUCCESS) {
            failReading("Install an offline text-to-speech voice in Android settings.");
            return;
        }
        ArrayList<String> chunks = splitText(text, TextToSpeech.getMaxSpeechInputLength());
        String last = id + ":" + (chunks.size() - 1);
        engine.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String utteranceId) { }
            @Override public void onDone(String utteranceId) {
                if (last.equals(utteranceId)) main.post(() -> finishReading(id));
            }
            @Override public void onError(String utteranceId) {
                if (utteranceId != null && utteranceId.startsWith(id + ":")) main.post(() -> {
                    if (id.equals(reading)) failReading("The Android reading voice stopped.");
                });
            }
        });
        for (int index = 0; index < chunks.size(); index++) {
            int mode = index == 0 ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD;
            if (engine.speak(chunks.get(index), mode, null, id + ":" + index) == TextToSpeech.ERROR) {
                failReading("Android could not read this passage.");
                return;
            }
        }
        speakResult.send(id, "reading", "");
    }

    static ArrayList<String> splitText(String text, int limit) {
        ArrayList<String> chunks = new ArrayList<>();
        int start = 0;
        while (start < text.length()) {
            int end = Math.min(start + limit, text.length());
            if (end < text.length()) {
                int space = text.lastIndexOf(' ', end);
                if (space > start + limit / 2) end = space;
                else if (Character.isLowSurrogate(text.charAt(end))) end--;
            }
            chunks.add(text.substring(start, end));
            start = end;
        }
        return chunks;
    }

    private void finishReading(String id) {
        if (!id.equals(reading)) return;
        reading = null;
        speakResult.send(id, "done", "");
    }

    private void failReading(String message) {
        if (reading == null) return;
        String id = reading;
        reading = null;
        if (engineReady) engine.stop();
        speakResult.send(id, "error", message);
    }

    void stopReading() {
        if (engineReady) engine.stop();
        if (reading != null) finishReading(reading);
    }

    void stopReading(String id) { if (id.equals(reading)) stopReading(); }

    void listen(String id, String language) {
        cancelListening();
        if (!SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
            dictateResult.send(id, "error", "On-device dictation is unavailable.");
            return;
        }
        listening = id;
        try {
            recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context);
            recognizer.setRecognitionListener(new RecognitionListener() {
                @Override public void onReadyForSpeech(Bundle params) {
                    if (id.equals(listening)) dictateResult.send(id, "recording", "");
                }
                @Override public void onBeginningOfSpeech() { }
                @Override public void onRmsChanged(float rms) { }
                @Override public void onBufferReceived(byte[] buffer) { }
                @Override public void onEndOfSpeech() { }
                @Override public void onPartialResults(Bundle partialResults) { }
                @Override public void onEvent(int eventType, Bundle params) { }
                @Override public void onError(int error) {
                    if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                        finishListening(id, "done", "");
                    } else {
                        finishListening(id, "error", "Android dictation is unavailable for this language. Check Android speech settings.");
                    }
                }
                @Override public void onResults(Bundle results) {
                    ArrayList<String> phrases = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    finishListening(id, "done", phrases == null || phrases.isEmpty() ? "" : phrases.get(0));
                }
            });
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
            if (!language.isBlank() && !language.equals("multi")) intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, language);
            recognizer.startListening(intent);
        } catch (RuntimeException error) {
            finishListening(id, "error", "Could not start on-device dictation.");
        }
    }

    private void finishListening(String id, String status, String value) {
        if (!id.equals(listening)) return;
        listening = null;
        if (recognizer != null) {
            recognizer.destroy();
            recognizer = null;
        }
        dictateResult.send(id, status, value);
    }

    void stopListening(String id) {
        if (!id.equals(listening) || recognizer == null) return;
        try { recognizer.stopListening(); }
        catch (RuntimeException error) { finishListening(id, "error", "Android dictation stopped."); }
    }

    void cancelListening() {
        if (listening != null) finishListening(listening, "done", "");
    }

    void cancelListening(String id) { if (id.equals(listening)) cancelListening(); }

    @Override public void close() {
        cancelListening();
        stopReading();
        engineReady = false;
        if (engine != null) engine.shutdown();
        engine = null;
    }
}
