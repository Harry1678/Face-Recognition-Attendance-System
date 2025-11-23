import org.bytedeco.javacv.*;
import org.bytedeco.opencv.opencv_core.*;
import org.bytedeco.opencv.opencv_objdetect.CascadeClassifier;

import javax.swing.*;
import java.io.File;

import static org.bytedeco.opencv.global.opencv_imgcodecs.imwrite;
import static org.bytedeco.opencv.global.opencv_imgproc.*;

public class FaceTrainer {
    public static void main(String[] args) throws FrameGrabber.Exception {
        // Prompt user for name
        String userName = JOptionPane.showInputDialog("Enter Your Name / Roll No:");
        if (userName == null || userName.trim().isEmpty()) {
            System.out.println("❌ Name is required.");
            return;
        }

        // Load Haar cascade classifier
        String classifierPath = "src/main/resources/haarcascade_frontalface_alt.xml";
        CascadeClassifier faceDetector = new CascadeClassifier(classifierPath);
        if (faceDetector.empty()) {
            System.err.println("❌ Could not load classifier file.");
            return;
        }

        // Start webcam
        OpenCVFrameGrabber grabber = new OpenCVFrameGrabber(0);
        grabber.start();
        OpenCVFrameConverter.ToMat converter = new OpenCVFrameConverter.ToMat();
        CanvasFrame canvas = new CanvasFrame("Face Registration - Move your head in different angles");
        canvas.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);

        int faceCount = 0;
        int maxImages = 80; // increased to 80 images for better training

        // Create user directory
        String outputDir = "dataset/" + userName;
        File dir = new File(outputDir);
        if (!dir.exists() && !dir.mkdirs()) {
            System.err.println("❌ Failed to create directory: " + outputDir);
            return;
        }

        long lastCaptureTime = 0;

        // Start capturing
        while (canvas.isVisible() && faceCount < maxImages) {
            Frame frame = grabber.grab();
            if (frame == null) continue;

            Mat matImage = converter.convert(frame);
            Mat grayImage = new Mat();
            cvtColor(matImage, grayImage, COLOR_BGR2GRAY);

            RectVector faces = new RectVector();
            faceDetector.detectMultiScale(grayImage, faces);

            for (int i = 0; i < faces.size(); i++) {
                Rect face = faces.get(i);

                // Enlarged rectangle around face
                rectangle(matImage, face, new Scalar(0, 255, 0, 1), 2, LINE_8, 0);


                long now = System.currentTimeMillis();
                if (now - lastCaptureTime > 300) { // 300ms between captures
                    Mat faceMat = new Mat(grayImage, face);
                    resize(faceMat, faceMat, new Size(160, 160));

                    String filePath = outputDir + "/face" + (faceCount + 1) + ".jpg";
                    imwrite(filePath, faceMat);
                    System.out.println("📸 Saved: " + filePath);
                    faceCount++;
                    lastCaptureTime = now;
                }

                // Show capture progress
                putText(matImage, "Captured: " + faceCount + "/" + maxImages,
                        new Point(10, 30), FONT_HERSHEY_SIMPLEX, 0.8,
                        new Scalar(255, 255, 0, 0), 2, LINE_AA, false);

            }

            canvas.showImage(converter.convert(matImage));
        }

        grabber.stop();
        canvas.dispose();
        System.out.println("✅ Face registration completed for: " + userName);
    }
}
