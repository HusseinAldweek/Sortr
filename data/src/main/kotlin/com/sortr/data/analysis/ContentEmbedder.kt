package com.sortr.data.analysis

import android.content.res.AssetManager
import android.graphics.Bitmap
import com.sortr.domain.analysis.ContentVectors
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Runs Google's MobileNet-V3 (small) image embedder (LiteRT) on a photo and returns its compact
 * content vector (see [ContentVectors]).
 *
 * The model takes a [inputSize]×[inputSize] RGB picture with values from 0 to 1, and gives a
 * feature vector of about a thousand numbers. Shapes are read from the model file.
 */
class ContentEmbedder private constructor(private val interpreter: Interpreter) : Closeable {

    val inputSize: Int
    private val input: ByteBuffer
    private val output: ByteBuffer
    private val outputSize: Int
    private val pixels: IntArray

    init {
        val inputTensor = interpreter.getInputTensor(0)
        val shape = inputTensor.shape()
        require(shape.size == 4 && shape[0] == 1 && shape[3] == 3 && shape[1] == shape[2] && inputTensor.dataType() == DataType.FLOAT32) {
            "Unsupported model input ${shape.contentToString()} ${inputTensor.dataType()}"
        }
        inputSize = shape[1]
        val outputTensor = interpreter.getOutputTensor(0)
        require(outputTensor.dataType() == DataType.FLOAT32) { "Unsupported model output type ${outputTensor.dataType()}" }
        outputSize = outputTensor.numElements()
        require(outputSize in 64..4096) { "Unsupported model output shape ${outputTensor.shape().contentToString()}" }
        input = ByteBuffer.allocateDirect(inputTensor.numBytes()).order(ByteOrder.nativeOrder())
        output = ByteBuffer.allocateDirect(outputTensor.numBytes()).order(ByteOrder.nativeOrder())
        pixels = IntArray(inputSize * inputSize)
    }

    /** [photo] must be [inputSize] square. */
    @Synchronized
    fun embed(photo: Bitmap): ByteArray {
        require(photo.width == inputSize && photo.height == inputSize) { "Photo must be $inputSize×$inputSize" }
        photo.getPixels(pixels, 0, inputSize, 0, 0, inputSize, inputSize)
        input.rewind()
        for (pixel in pixels) {
            input.putFloat(((pixel shr 16) and 0xFF) / 255f)
            input.putFloat(((pixel shr 8) and 0xFF) / 255f)
            input.putFloat((pixel and 0xFF) / 255f)
        }
        input.rewind()
        output.rewind()
        interpreter.run(input, output)
        output.rewind()
        return ContentVectors.compact(FloatArray(outputSize) { output.getFloat() })
    }

    override fun close() = interpreter.close()

    companion object {
        const val MODEL_PATH = "models/mobilenet_v3_small.tflite"

        fun load(assets: AssetManager): ContentEmbedder {
            val bytes = assets.open(MODEL_PATH).use { it.readBytes() }
            val model = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder())
            model.put(bytes).rewind()
            val interpreter = Interpreter(model, Interpreter.Options().setNumThreads(2))
            return try {
                ContentEmbedder(interpreter)
            } catch (e: Exception) {
                interpreter.close()
                throw e
            }
        }
    }
}
