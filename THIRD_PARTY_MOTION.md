# 本地动作识别组件

Android 应用离线运行人体关键点模型。相机画面在采集手机上处理，使用者无需登录或下载模型。

- [Google MoveNet SinglePose Lightning，float16](https://www.kaggle.com/models/google/movenet/TfLite/singlepose-lightning-tflite-float16)，TensorFlow Lite 版本 1，Apache License 2.0。原始归档中的 `4.tflite` 原样保存为 `app/src/main/assets/movenet.tflite`。
- [TensorFlow Lite 2.14.0](https://repo.maven.apache.org/maven2/org/tensorflow/tensorflow-lite/2.14.0/) 和 [TensorFlow Lite API 2.14.0](https://repo.maven.apache.org/maven2/org/tensorflow/tensorflow-lite-api/2.14.0/)，Apache License 2.0。两个 AAR 中的 `classes.jar` 位于 `app/libs`，运行库中的 ARM 共享库位于 `app/src/main/jniLibs`。

项目与 APK 均包含 [许可证及第三方声明](app/src/main/assets/LICENSE-TFLite.txt)。

| 文件 | SHA-256 |
| --- | --- |
| movenet.tflite | `0fac2226112d0371903ca86e3853cec24ef603a0b2f96f589b180f0ebdd135ab` |
| tensorflow-lite-2.14.0.aar | `709db81fbfba461b1ed27e9c1e83817c2d7cc60469074eaa36c88fb8dbea4886` |
| tensorflow-lite-api-2.14.0.aar | `1d1ffffe9d15969882c856249a3018ccd2199319e195a63b7b58699fc8cb836f` |

## 识别与测试

竖放手机，固定机位，让一人自然站立，全身入镜约一秒。采集端依据肩、髋、膝、踝位置建立站立基准。跳跃需要肩和髋一起上升，并检查脚是否离地。下蹲和起身使用不同的触发阈值，减少动作在临界位置反复切换。离开画面超过 2.5 秒会清除基准。

在项目根目录运行以下命令，可独立验证关键点状态切换、短暂遮挡和四种预览方向的 NV21 采样。测试仅需 JDK，无需接手机。

```bash
JDK="${JAVA_HOME:-$PWD/.tools/jdk/Contents/Home}"
mkdir -p build/motion-tests
"$JDK/bin/javac" --release 8 -encoding UTF-8 -d build/motion-tests \
  app/src/main/java/com/cloudhop/game/{Gait,Move,BodyMotion}.java \
  app/src/main/java/com/cloudhop/game/MoveNetInput.java \
  app/src/test/java/com/cloudhop/game/BodyMotionTest.java
"$JDK/bin/java" -cp build/motion-tests com.cloudhop.game.BodyMotionTest
```

另用 [TensorFlow 公开示例](https://www.tensorflow.org/hub/tutorials/movenet) 和 [开源运动计数项目的测试素材](https://github.com/Shalbulov/exercise_counter/tree/main/videos) 在开发机上验证了视频帧推理。测试时将第一帧短暂保持作为站立基准，再逐帧输入内置模型与动作判断器。测试素材未随应用分发。实际识别效果仍受光线、机位和遮挡影响。
