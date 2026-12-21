package com.neccit.ic705remote.audio

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.FileDescriptor
import java.io.IOException
import java.nio.ByteOrder

private const val TIMEOUT_US = 10_000L
private const val MAX_IDLE_POLLS = 500 // about 5 s

/** Encodes to AAC in an MP4 container. The file is unusable until [close] has finished. */
class M4aWriter(output: FileDescriptor, private val sampleRate: Int) : AudioSink {
    private val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
    private val muxer: MediaMuxer
    private val info = MediaCodec.BufferInfo()
    private var track = -1
    private var samplesIn = 0L

    init {
        try {
            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 1).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, if (sampleRate <= 16_000) 32_000 else 64_000)
            }
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            muxer = MediaMuxer(output, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        } catch (e: Exception) {
            codec.release()
            throw e
        }
    }

    override fun write(samples: ShortArray) {
        var offset = 0
        var idle = 0
        while (offset < samples.size) {
            val index = codec.dequeueInputBuffer(TIMEOUT_US)
            if (index >= 0) {
                val buffer = codec.getInputBuffer(index)!!.order(ByteOrder.nativeOrder()).asShortBuffer()
                val n = minOf(buffer.remaining(), samples.size - offset)
                buffer.put(samples, offset, n)
                codec.queueInputBuffer(index, 0, n * 2, presentationTimeUs(), 0)
                offset += n
                samplesIn += n
                idle = 0
            } else if (++idle > MAX_IDLE_POLLS) {
                throw IOException("The audio encoder stopped responding")
            }
            drain()
        }
    }

    override fun close() {
        try {
            finish()
        } finally {
            codec.release()
            muxer.release()
        }
    }

    private fun finish() {
        var idle = 0
        while (true) {
            val index = codec.dequeueInputBuffer(TIMEOUT_US)
            if (index >= 0) {
                codec.queueInputBuffer(index, 0, 0, presentationTimeUs(), MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                break
            }
            drain()
            if (++idle > MAX_IDLE_POLLS) throw IOException("The audio encoder stopped responding")
        }
        idle = 0
        while (!drain(TIMEOUT_US)) {
            if (++idle > MAX_IDLE_POLLS) throw IOException("The audio encoder did not finish")
        }
        codec.stop()
        if (track < 0) throw IOException("No audio was recorded")
        muxer.stop()
    }

    /** Moves finished packets to the file. Returns true at the end of the stream. */
    private fun drain(timeoutUs: Long = 0): Boolean {
        while (true) {
            val index = codec.dequeueOutputBuffer(info, timeoutUs)
            when {
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    track = muxer.addTrack(codec.outputFormat)
                    muxer.start()
                }
                index >= 0 -> {
                    val isConfig = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                    if (info.size > 0 && !isConfig && track >= 0) {
                        muxer.writeSampleData(track, codec.getOutputBuffer(index)!!, info)
                    }
                    codec.releaseOutputBuffer(index, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return true
                }
                else -> return false
            }
        }
    }

    private fun presentationTimeUs() = samplesIn * 1_000_000 / sampleRate
}
