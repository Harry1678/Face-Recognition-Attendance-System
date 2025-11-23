import os
import shutil

java_captured_dir = r'C:\Users\harsh\IdeaProjects\attedence\captured'
flask_static_captured_dir = 'static/captured'
os.makedirs(flask_static_captured_dir, exist_ok=True)

for file in os.listdir(java_captured_dir):
    src_path = os.path.join(java_captured_dir, file)
    dst_path = os.path.join(flask_static_captured_dir, file)
    if os.path.isfile(src_path) and not os.path.exists(dst_path):
        shutil.copy2(src_path, dst_path)
        print(f"✅ Copied: {file}")
