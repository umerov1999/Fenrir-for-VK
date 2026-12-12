#include <iostream>
#include <sstream>
#include <cstring>
#include <jni.h>
#include "fenrir_native.h"
#include "ts/MpegTsDemuxer.h"

extern "C" {
#include <libavformat/avformat.h>
#include <libavcodec/avcodec.h>
#include <libavutil/error.h>
}

#define BUFFERSIZE 8196

static bool
repackAudio(const std::string &inputFile, const std::string &outputFile,
            const std::string &format) {
    AVFormatContext *input = nullptr;
    AVFormatContext *output = nullptr;
    AVPacket *pkt = nullptr;

    bool success = false;

    do {
        int ret = avformat_open_input(&input, inputFile.c_str(), nullptr, nullptr);
        if (ret < 0 || !input) {
            break;
        }

        ret = avformat_find_stream_info(input, nullptr);
        if (ret < 0) {
            break;
        }

        if (input->nb_streams == 0) {
            break;
        }

        int audioIndex = -1;

        for (unsigned int i = 0; i < input->nb_streams; ++i) {
            if (!input->streams[i] || !input->streams[i]->codecpar) {
                continue;
            }

            AVCodecParameters *p = input->streams[i]->codecpar;

            if (p->codec_type == AVMEDIA_TYPE_AUDIO &&
                (format != "flac" || p->codec_id == AV_CODEC_ID_FLAC)) {
                audioIndex = static_cast<int>(i);
                break;
            }
        }

        if (audioIndex < 0) {
            break;
        }

        ret = avformat_alloc_output_context2(
                &output,
                nullptr,
                format.c_str(),
                outputFile.c_str()
        );

        if (ret < 0 || !output) {
            break;
        }

        AVStream *inStream = input->streams[audioIndex];
        AVStream *outStream = avformat_new_stream(output, nullptr);

        if (!outStream || !outStream->codecpar) {
            break;
        }

        ret = avcodec_parameters_copy(
                outStream->codecpar,
                inStream->codecpar
        );

        if (ret < 0) {
            break;
        }

        outStream->codecpar->codec_tag = 0;
        outStream->time_base = inStream->time_base;

        if (!(output->oformat->flags & AVFMT_NOFILE)) {
            ret = avio_open(
                    &output->pb,
                    outputFile.c_str(),
                    AVIO_FLAG_WRITE
            );

            if (ret < 0) {
                break;
            }
        }
        if (format == "ipod") {
            AVDictionary *opts = nullptr;
            av_dict_set(
                    &opts,
                    "movflags",
                    "+faststart",
                    0
            );
            ret = avformat_write_header(output, &opts);
            av_dict_free(&opts);
        } else {
            ret = avformat_write_header(output, nullptr);
        }
        if (ret < 0) {
            break;
        }
        pkt = av_packet_alloc();
        if (!pkt) {
            break;
        }
        while ((ret = av_read_frame(input, pkt)) >= 0) {
            if (pkt->stream_index == audioIndex) {
                pkt->stream_index = outStream->index;
                av_packet_rescale_ts(
                        pkt,
                        inStream->time_base,
                        outStream->time_base
                );

                ret = av_interleaved_write_frame(output, pkt);
                av_packet_unref(pkt);
                if (ret < 0) {
                    break;
                }
            } else {
                av_packet_unref(pkt);
            }
        }
        if (ret != AVERROR_EOF) {
            break;
        }
        ret = av_write_trailer(output);
        if (ret < 0) {
            break;
        }
        success = true;

    } while (false);

    if (pkt) {
        av_packet_free(&pkt);
    }
    if (output) {
        if (output->pb) {
            avio_closep(&output->pb);
        }

        avformat_free_context(output);
    }
    if (input) {
        avformat_close_input(&input);
    }

    return success;
}

extern "C" JNIEXPORT jint JNICALL
Java_dev_ragnarok_fenrir_module_hls_TSDemuxer_unpackNative(JNIEnv *env, jobject, jstring input,
                                                           jstring output) {
    char const *inputString = SafeGetStringUTFChars(env, input, nullptr);
    char const *outputString = SafeGetStringUTFChars(env, output, nullptr);
    std::string inputPath = inputString;
    std::string outputPath = outputString;
    if (inputString != nullptr) {
        env->ReleaseStringUTFChars(input, inputString);
    }
    if (outputString != nullptr) {
        env->ReleaseStringUTFChars(output, outputString);
    }

    FILE *fileIn = fopen(inputPath.c_str(), "rb");
    if (!fileIn) {
        return 0;
    }
    fseek(fileIn, 0, SEEK_END);
    long sz = ftell(fileIn);
    fseek(fileIn, 0, SEEK_SET);
    if (sz <= 0) {
        fclose(fileIn);
        return 0;
    }

    FILE *fileOut = fopen(outputPath.c_str(), "wb");
    if (!fileOut) {
        fclose(fileIn);
        return 0;
    }

    auto isAacFormat = std::make_shared<bool>(false);
    auto isHasWriteError = std::make_shared<bool>(false);
    auto demuxer = std::make_shared<MpegTsDemuxer>(
            [fileOut, isAacFormat, isHasWriteError](const uint8_t *payload, size_t size,
                                                    AudioFormat format) {
                if (format == AudioFormat::AAC_ADTS) {
                    *isAacFormat = true;
                }
                if (fwrite(payload, sizeof(uint8_t), size, fileOut) != size) {
                    *isHasWriteError = true;
                }
            });

    std::string data;
    data.resize(BUFFERSIZE);
    size_t n = 0;
    while ((n = fread(data.data(), sizeof(uint8_t), BUFFERSIZE, fileIn)) >= BUFFERSIZE) {
        demuxer->ProcessBytes(reinterpret_cast<const uint8_t *>(data.data()), n);
        if (*isHasWriteError) {
            fclose(fileIn);
            fclose(fileOut);
            return false;
        }
    }
    if (n > 0) {
        data.resize(n);
        n = fread(data.data(), sizeof(uint8_t), n, fileIn);
        demuxer->ProcessBytes(reinterpret_cast<const uint8_t *>(data.data()), n);
        if (*isHasWriteError) {
            fclose(fileIn);
            fclose(fileOut);
            return false;
        }
    }
    fclose(fileIn);
    fclose(fileOut);

    int ret = 1;
    if (*isAacFormat) {
        ret = 2;
        if (repackAudio(outputPath, outputPath + ".m4a", "ipod")) {
            std::remove(outputPath.c_str());
            std::rename((outputPath + ".m4a").c_str(), outputPath.c_str());
            ret = 3;
        }
    }

    return ret;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_dev_ragnarok_fenrir_module_hls_TSDemuxer_repackAudioFlacNative(JNIEnv *env, jobject,
                                                                    jstring input,
                                                                    jstring output) {
    char const *inputString = SafeGetStringUTFChars(env, input, nullptr);
    char const *outputString = SafeGetStringUTFChars(env, output, nullptr);
    std::string inputPath = inputString;
    std::string outputPath = outputString;
    if (inputString != nullptr) {
        env->ReleaseStringUTFChars(input, inputString);
    }
    if (outputString != nullptr) {
        env->ReleaseStringUTFChars(output, outputString);
    }

    bool ret = repackAudio(inputPath, outputPath, "flac");
    if (ret) {
        std::remove(inputPath.c_str());
    }
    return ret;
}