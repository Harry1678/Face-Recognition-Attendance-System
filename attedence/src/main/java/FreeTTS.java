import com.sun.speech.freetts.Voice;
import com.sun.speech.freetts.VoiceManager;

public class FreeTTS {
    public static void main(String[] args) {
        // Set the voice directory path to KevinVoiceDirectory
        System.setProperty("freetts.voices",
                "com.sun.speech.freetts.en.us.cmu_us_kal.KevinVoiceDirectory");

        // Load the voice
        Voice voice = VoiceManager.getInstance().getVoice("kevin16");

        if (voice == null) {
            System.err.println("❌ Voice 'kevin16' not found. Make sure cmu_us_kal.jar is correctly added.");
            return;
        }

        voice.allocate();  // Initialize the voice engine

        voice.speak("Hello Harsh! Text to speech using Free TTS is working perfectly.");

        voice.deallocate();  // Free resources
    }
}
