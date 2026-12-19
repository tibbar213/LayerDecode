# 第三方说明

## Gradle Wrapper

`gradlew`、`gradlew.bat` 和 `gradle/wrapper/gradle-wrapper.jar` 由 Gradle 9.6.0 生成，用于构建项目。原始脚本保留版权及许可声明，详见 [Gradle Wrapper 许可](licenses/Gradle-Wrapper.txt)。发行包和 Wrapper 文件可对照 [Gradle 官方 SHA-256 列表](https://gradle.org/release-checksums/) 核对。

## HTML 实体表

`tools/entities.py` 使用 Python 3.15.0 标准库的 [html.entities.html5](https://docs.python.org/3/library/html.entities.html#html.entities.html5)，从 [HTML 命名字符引用](https://html.spec.whatwg.org/multipage/named-characters.html) 中选取以分号结尾的名称，移除末尾分号，按名称排序，将 Unicode 码点保存为十六进制字符串并写入 `Entities.java`。

相关数据来源于 Python Software Foundation 及其贡献者，随附 [Python 许可文本](licenses/Python.txt)。Android 应用运行时不需要 Python。
