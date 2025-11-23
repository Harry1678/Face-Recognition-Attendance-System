import org.bytedeco.opencv.opencv_core.*;
import org.bytedeco.opencv.opencv_face.LBPHFaceRecognizer;

import java.io.File;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.List;

import static org.bytedeco.opencv.global.opencv_core.CV_32SC1;
import static org.bytedeco.opencv.global.opencv_imgcodecs.imread;
import static org.bytedeco.opencv.global.opencv_imgproc.COLOR_BGR2GRAY;
import static org.bytedeco.opencv.global.opencv_imgproc.cvtColor;

public class FaceRecognizerTrainer {
    public static void main(String[] args) {
        String datasetPath = "dataset";
        File datasetDir = new File(datasetPath);

        if (!datasetDir.exists() || !datasetDir.isDirectory()) {
            System.err.println("❌ Dataset folder not found: " + datasetPath);
            return;
        }

        List<Mat> imagesList = new ArrayList<>();
        List<Integer> labelsList = new ArrayList<>();
        int label = 0;

        for (File personDir : datasetDir.listFiles()) {
            if (personDir.isDirectory()) {
                File[] imageFiles = personDir.listFiles((dir, name) -> name.endsWith(".jpg") || name.endsWith(".png"));
                if (imageFiles == null || imageFiles.length == 0) {
                    System.out.println("⚠️ No images found in: " + personDir.getName());
                    continue;
                }

                for (File imgFile : imageFiles) {
                    Mat img = imread(imgFile.getAbsolutePath());
                    if (img.empty()) {
                        System.out.println("⚠️ Could not read image: " + imgFile.getName());
                        continue;
                    }
                    Mat gray = new Mat();
                    cvtColor(img, gray, COLOR_BGR2GRAY);
                    imagesList.add(gray);
                    labelsList.add(label);
                }

                System.out.println("✅ Processed folder: " + personDir.getName() + " -> Label " + label);
                label++;
            }
        }

        if (imagesList.isEmpty()) {
            System.err.println("❌ No valid images found in dataset.");
            return;
        }

        // Convert image list to MatVector
        MatVector images = new MatVector(imagesList.size());
        for (int i = 0; i < imagesList.size(); i++) {
            images.put(i, imagesList.get(i));
        }

        // Convert label list to Mat
        Mat labels = new Mat(imagesList.size(), 1, CV_32SC1);
        IntBuffer labelsBuf = labels.createBuffer();
        for (int i = 0; i < labelsList.size(); i++) {
            labelsBuf.put(i, labelsList.get(i));
        }

        // Train the recognizer
        LBPHFaceRecognizer recognizer = LBPHFaceRecognizer.create();
        recognizer.train(images, labels);
        recognizer.save("trainedModel.yml");

        System.out.println("🎉 Model training complete. Saved as trainedModel.yml");
    }
}
