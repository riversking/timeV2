#!/bin/bash

# 检查是否提供了 proto 文件参数
if [ $# -eq 0 ]; then
    echo "用法: $0 <proto文件路径>"
    echo "示例: $0 /path/to/your/userservice_protos.proto"
    exit 1
fi

# 获取 proto 文件路径
PROTO_FILE_PATH="$1"

# 检查 proto 文件是否存在
if [ ! -f "${PROTO_FILE_PATH}" ]; then
    echo "错误: 文件 ${PROTO_FILE_PATH} 不存在。"
    exit 1
fi

# 获取 proto 文件名（不含路径和扩展名）
PROTO_FILE=$(basename "${PROTO_FILE_PATH}" .proto)

# 设置项目目录（脚本所在目录，避免从其他目录运行时把 proto 复制到嵌套 src/ 下）
PROJECT_DIR="$(cd "$(dirname "$0")" && pwd)"
BUILD_DIR="${PROJECT_DIR}/build"
CLASSES_DIR="${BUILD_DIR}/classes"
LIB_DIR="${BUILD_DIR}/lib"
PROTO_DIR="${PROJECT_DIR}"

# 创建必要的目录
mkdir -p "${CLASSES_DIR}"
mkdir -p "${LIB_DIR}"
mkdir -p "${PROTO_DIR}"

# 复制 proto 文件到项目目录（源文件已在目标目录时跳过）
if [ "$(cd "$(dirname "${PROTO_FILE_PATH}")" && pwd)/$(basename "${PROTO_FILE_PATH}")" != "${PROTO_DIR}/${PROTO_FILE}.proto" ]; then
    cp "${PROTO_FILE_PATH}" "${PROTO_DIR}/"
fi

# 检查 protoc 是否安装
if ! command -v protoc &> /dev/null; then
    echo "错误: protoc 未安装。请先安装 Protobuf 编译器。"
    exit 1
fi

# 检查 Java 编译器是否安装
if ! command -v javac &> /dev/null; then
    echo "错误: javac 未安装。请先安装 JDK。"
    exit 1
fi

# 设置 Protobuf 版本
PROTOBUF_VERSION="4.33.2"

# 检查 protoc 版本
PROTOC_VERSION=$(protoc --version | cut -d' ' -f2)
echo "protoc 版本: ${PROTOC_VERSION}"
echo "Protobuf Java 库版本: ${PROTOBUF_VERSION}"

# 检查版本是否匹配
if [[ "${PROTOC_VERSION}" != "${PROTOBUF_VERSION}"* ]]; then
    echo "警告: protoc 版本 (${PROTOC_VERSION}) 与 Protobuf Java 库版本 (${PROTOBUF_VERSION}) 不匹配，可能会导致问题。"
    echo "请确保使用相同版本的 protoc 和 Protobuf Java 库。"
fi

# 检查 Protobuf Java 库是否存在
PROTOBUF_JAR="${LIB_DIR}/protobuf-java-${PROTOBUF_VERSION}.jar"
if [ ! -f "${PROTOBUF_JAR}" ]; then
    echo "下载 Protobuf Java 库..."
    curl -o "${PROTOBUF_JAR}" "https://repo1.maven.org/maven2/com/google/protobuf/protobuf-java/${PROTOBUF_VERSION}/protobuf-java-${PROTOBUF_VERSION}.jar"
    if [ $? -ne 0 ]; then
        echo "错误: 下载 Protobuf Java 库失败。"
        exit 1
    fi
fi

# 清理旧的生成的代码
echo "清理旧的生成的代码..."
rm -rf "${CLASSES_DIR}"
mkdir -p "${CLASSES_DIR}"

# 编译 .proto 文件
echo "编译 .proto 文件: ${PROTO_FILE}.proto"
protoc --proto_path="${PROTO_DIR}" --java_out="${CLASSES_DIR}" "${PROTO_DIR}/${PROTO_FILE}.proto"
if [ $? -ne 0 ]; then
    echo "错误: .proto 文件编译失败。"
    exit 1
fi

# 编译 Java 文件
echo "编译 Java 文件..."
# shellcheck disable=SC2046
javac -cp "${PROTOBUF_JAR}" -d "${CLASSES_DIR}" $(find "${CLASSES_DIR}" -name "*.java")
if [ $? -ne 0 ]; then
    echo "错误: Java 文件编译失败。"
    exit 1
fi

# 创建 Manifest 文件
echo "Class-Path: lib/protobuf-java-${PROTOBUF_VERSION}.jar" > "${BUILD_DIR}/MANIFEST.MF"

# 创建 JAR 包
echo "创建 JAR 包: ${PROTO_FILE}.jar"
jar cfm "${BUILD_DIR}/${PROTO_FILE}.jar" "${BUILD_DIR}/MANIFEST.MF" -C "${CLASSES_DIR}" .
if [ $? -ne 0 ]; then
    echo "错误: JAR 包创建失败。"
    exit 1
fi
rm -rf /Users/riversking/Desktop/timeV2/proto-util/src/main/proto/build/classes
echo "构建完成！JAR 包已创建: ${BUILD_DIR}/${PROTO_FILE}.jar"
