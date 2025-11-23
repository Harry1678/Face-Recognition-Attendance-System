// ✅ Only include this if your file is inside src/main/java/org/example/


import org.bytedeco.javacv.*;
import org.bytedeco.opencv.opencv_core.*;
import org.bytedeco.opencv.opencv_objdetect.CascadeClassifier;


import static org.bytedeco.opencv.global.opencv_imgproc.*;

import javax.swing.*;

public class FaceDetectionDemo {
    public static void main(String[] args) throws FrameGrabber.Exception {
        String classifierPath = "src/main/resources/haarcascade_frontalface_alt.xml";
        CascadeClassifier faceDetector = new CascadeClassifier(classifierPath);

        if (faceDetector.empty()) {
            System.err.println("❌ Could not load classifier file: " + classifierPath);
            return;
        }

        OpenCVFrameGrabber grabber = new OpenCVFrameGrabber(0);
        grabber.start();

        OpenCVFrameConverter.ToMat converter = new OpenCVFrameConverter.ToMat();
        CanvasFrame canvas = new CanvasFrame("Webcam Face Detection");
        canvas.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        canvas.setCanvasSize(640, 480);

        Mat matImage;
        RectVector faces = new RectVector();

        while (canvas.isVisible()) {
            Frame frame = grabber.grab();
            if (frame == null) continue;

            matImage = converter.convert(frame);
            faceDetector.detectMultiScale(matImage, faces);

            for (int i = 0; i < faces.size(); i++) {
                Rect face = faces.get(i);
                rectangle(matImage, face, new Scalar(0, 255, 0, 1));
            }

            canvas.showImage(converter.convert(matImage));
        }

        grabber.stop();
        canvas.dispose();
    }
}
