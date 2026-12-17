package com.example.processing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLUtils
import android.opengl.Matrix
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.Surface
import androidx.camera.core.SurfaceOutput
import androidx.camera.core.SurfaceProcessor
import androidx.camera.core.SurfaceRequest
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.Executor
import kotlin.math.max

/**
 * Shared GLSL ES 2.0 tone-mapping, Photographic Styles, and iOS Filter shader core.
 * Runs directly on the Samsung A12 Nacho Mali-G52 MP1 GPU for 0-copy live camera preview
 * and fast high-resolution offscreen photo export.
 */
internal object GlShaderProgram {

    const val VERTEX_SHADER = """
        attribute vec4 aPosition;
        attribute vec4 aTexCoord;
        uniform mat4 uTexMatrix;
        varying vec2 vTexCoord;
        void main() {
            gl_Position = aPosition;
            vTexCoord = (uTexMatrix * aTexCoord).xy;
        }
    """

    private const val SHARED_FRAGMENT_BODY = """
        precision mediump float;
        varying vec2 vTexCoord;

        uniform float uExposure;
        uniform float uContrast;
        uniform float uBrightness;
        uniform float uSaturation;
        uniform float uVibrance;
        uniform float uWarmth;
        uniform float uTint;
        uniform float uHighlights;
        uniform float uShadows;
        uniform float uBrilliance;
        uniform float uVignette;
        uniform float uMonochrome;
        uniform float uSharpness;
        uniform vec2 uTexelSize;

        vec3 applyColorGrade(vec3 color, vec2 uv) {
            // 1. Exposure & Brightness
            float expFactor = pow(2.0, uExposure * 0.9);
            color *= expFactor;
            color += vec3(uBrightness);

            // 2. Brilliance (lifts midtones & subtle local pop without clipping)
            float lum = dot(color, vec3(0.299, 0.587, 0.114));
            float midWeight = 1.0 - abs(lum * 2.0 - 1.0);
            color += vec3(uBrilliance * 0.18 * midWeight);

            // 3. Shadows & Highlights recovery
            float shadowMask = pow(clamp(1.0 - lum, 0.0, 1.0), 1.8);
            float highlightMask = pow(clamp(lum, 0.0, 1.0), 1.8);
            color += vec3(uShadows * 0.28 * shadowMask);
            color += vec3(uHighlights * 0.26 * highlightMask);

            // 4. Warmth & Tint
            color.r += uWarmth * 0.09;
            color.b -= uWarmth * 0.09;
            color.g -= uTint * 0.06;
            color.r += uTint * 0.03;
            color.b += uTint * 0.03;

            // 5. Contrast around mid-gray (0.5)
            color = (color - vec3(0.5)) * uContrast + vec3(0.5);
            color = clamp(color, 0.0, 1.0);

            // 6. Smart Vibrance (boosts low-saturation pixels more than skin/high-sat)
            float maxC = max(color.r, max(color.g, color.b));
            float minC = min(color.r, min(color.g, color.b));
            float sat = maxC - minC;
            float vibranceScale = 1.0 + uVibrance * (1.0 - clamp(sat * 1.4, 0.0, 1.0));
            float gLum = dot(color, vec3(0.299, 0.587, 0.114));
            color = mix(vec3(gLum), color, clamp(vibranceScale, 0.0, 2.0));

            // 7. Global Saturation
            gLum = dot(color, vec3(0.299, 0.587, 0.114));
            color = mix(vec3(gLum), color, uSaturation);

            // 8. Monochrome blend (Mono / Silvertone / Noir)
            if (uMonochrome > 0.001) {
                float monoLum = dot(color, vec3(0.299, 0.587, 0.114));
                vec3 monoColor = vec3(monoLum);
                // Preserve subtle cool/warm tint for Silvertone / Noir
                monoColor.r += uWarmth * 0.03;
                monoColor.b -= uWarmth * 0.03;
                color = mix(color, clamp(monoColor, 0.0, 1.0), uMonochrome);
            }

            // 9. Optical Vignette
            if (uVignette > 0.001) {
                vec2 centered = uv - vec2(0.5);
                float dist = dot(centered, centered) * 2.2;
                float vig = 1.0 - clamp(dist * uVignette, 0.0, 0.82);
                color *= vig;
            }

            return clamp(color, 0.0, 1.0);
        }
    """

    const val FRAGMENT_SHADER_OES = """
        #extension GL_OES_EGL_image_external : require
        uniform samplerExternalOES uTexture;
        $SHARED_FRAGMENT_BODY
        void main() {
            vec4 tex = texture2D(uTexture, vTexCoord);
            vec3 graded = applyColorGrade(tex.rgb, vTexCoord);
            gl_FragColor = vec4(graded, tex.a);
        }
    """

    const val FRAGMENT_SHADER_2D = """
        uniform sampler2D uTexture;
        $SHARED_FRAGMENT_BODY
        void main() {
            vec4 tex = texture2D(uTexture, vTexCoord);
            vec3 base = tex.rgb;
            if (uSharpness > 0.001) {
                vec3 n = texture2D(uTexture, vTexCoord + vec2(0.0, uTexelSize.y)).rgb;
                vec3 s = texture2D(uTexture, vTexCoord - vec2(0.0, uTexelSize.y)).rgb;
                vec3 e = texture2D(uTexture, vTexCoord + vec2(uTexelSize.x, 0.0)).rgb;
                vec3 w = texture2D(uTexture, vTexCoord - vec2(uTexelSize.x, 0.0)).rgb;
                vec3 blur = (n + s + e + w) * 0.25;
                base = clamp(base + (base - blur) * (uSharpness * 1.4), 0.0, 1.0);
            }
            vec3 graded = applyColorGrade(base, vTexCoord);
            gl_FragColor = vec4(graded, tex.a);
        }
    """

    val QUAD_COORDS = floatArrayOf(
        -1f, -1f,
        1f, -1f,
        -1f, 1f,
        1f, 1f
    )

    val TEX_COORDS = floatArrayOf(
        0f, 0f,
        1f, 0f,
        0f, 1f,
        1f, 1f
    )

    fun floatBuffer(data: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(data.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(data)
                position(0)
            }

    fun buildProgram(vertexSource: String, fragmentSource: String): Int {
        val vShader = compileShader(GLES20.GL_VERTEX_SHADER, vertexSource)
        val fShader = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSource)
        val program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vShader)
        GLES20.glAttachShader(program, fShader)
        GLES20.glLinkProgram(program)
        val status = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
        GLES20.glDeleteShader(vShader)
        GLES20.glDeleteShader(fShader)
        if (status[0] == 0) {
            val log = GLES20.glGetProgramInfoLog(program)
            GLES20.glDeleteProgram(program)
            throw IllegalStateException("GL link error: $log")
        }
        return program
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES20.glGetShaderInfoLog(shader)
            GLES20.glDeleteShader(shader)
            throw IllegalStateException("GL compile error: $log")
        }
        return shader
    }
}

internal class UniformHandles(program: Int) {
    val aPosition = GLES20.glGetAttribLocation(program, "aPosition")
    val aTexCoord = GLES20.glGetAttribLocation(program, "aTexCoord")
    val uTexMatrix = GLES20.glGetUniformLocation(program, "uTexMatrix")
    val uTexture = GLES20.glGetUniformLocation(program, "uTexture")
    val uExposure = GLES20.glGetUniformLocation(program, "uExposure")
    val uContrast = GLES20.glGetUniformLocation(program, "uContrast")
    val uBrightness = GLES20.glGetUniformLocation(program, "uBrightness")
    val uSaturation = GLES20.glGetUniformLocation(program, "uSaturation")
    val uVibrance = GLES20.glGetUniformLocation(program, "uVibrance")
    val uWarmth = GLES20.glGetUniformLocation(program, "uWarmth")
    val uTint = GLES20.glGetUniformLocation(program, "uTint")
    val uHighlights = GLES20.glGetUniformLocation(program, "uHighlights")
    val uShadows = GLES20.glGetUniformLocation(program, "uShadows")
    val uBrilliance = GLES20.glGetUniformLocation(program, "uBrilliance")
    val uVignette = GLES20.glGetUniformLocation(program, "uVignette")
    val uMonochrome = GLES20.glGetUniformLocation(program, "uMonochrome")
    val uSharpness = GLES20.glGetUniformLocation(program, "uSharpness")
    val uTexelSize = GLES20.glGetUniformLocation(program, "uTexelSize")

    fun bindUniforms(u: ShaderUniforms, texelW: Float = 0f, texelH: Float = 0f) {
        GLES20.glUniform1f(uExposure, u.exposure)
        GLES20.glUniform1f(uContrast, u.contrast)
        GLES20.glUniform1f(uBrightness, u.brightness)
        GLES20.glUniform1f(uSaturation, u.saturation)
        GLES20.glUniform1f(uVibrance, u.vibrance)
        GLES20.glUniform1f(uWarmth, u.warmth)
        GLES20.glUniform1f(uTint, u.tint)
        GLES20.glUniform1f(uHighlights, u.highlights)
        GLES20.glUniform1f(uShadows, u.shadows)
        GLES20.glUniform1f(uBrilliance, u.brilliance)
        GLES20.glUniform1f(uVignette, u.vignette)
        GLES20.glUniform1f(uMonochrome, u.monochrome)
        if (uSharpness >= 0) GLES20.glUniform1f(uSharpness, u.sharpness)
        if (uTexelSize >= 0) GLES20.glUniform2f(uTexelSize, texelW, texelH)
    }
}

/**
 * Real-time GPU SurfaceProcessor attached to CameraX Preview via CameraEffect.
 * Performs 0-copy hardware OES texture grading on Mali-G52 MP1.
 */
class CameraGlSurfaceProcessor(
    private val onPipelineError: () -> Unit = {}
) : SurfaceProcessor {

    private val glThread = HandlerThread("LuminaGlPreview").apply { start() }
    private val glHandler = Handler(glThread.looper)
    val executor: Executor = Executor { runnable ->
        if (!isReleased) glHandler.post(runnable)
    }

    @Volatile
    private var currentUniforms = ShaderUniforms()

    @Volatile
    private var isReleased = false

    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglConfig: EGLConfig? = null
    private var dummySurface: EGLSurface = EGL14.EGL_NO_SURFACE

    private var program = 0
    private var handles: UniformHandles? = null
    private var oesTextureId = 0

    private val quadBuffer = GlShaderProgram.floatBuffer(GlShaderProgram.QUAD_COORDS)
    private val texBuffer = GlShaderProgram.floatBuffer(GlShaderProgram.TEX_COORDS)

    private var outputSurface: SurfaceOutput? = null
    private var outputEglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var currentOutputSurface: Surface? = null
    private val textureTransform = FloatArray(16)
    private val surfaceTransform = FloatArray(16)

    init {
        glHandler.post {
            try {
                initEgl()
            } catch (t: Throwable) {
                Log.w("LuminaGl", "EGL preview init failed, falling back", t)
                onPipelineError()
            }
        }
    }

    fun updateUniforms(uniforms: ShaderUniforms) {
        currentUniforms = uniforms
    }

    private fun initEgl() {
        eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        check(EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) { "eglInitialize failed" }

        val attribs = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGLExt.EGL_RECORDABLE_ANDROID, 1,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        check(EGL14.eglChooseConfig(eglDisplay, attribs, 0, configs, 0, 1, numConfigs, 0)) {
            "eglChooseConfig failed"
        }
        eglConfig = configs[0] ?: error("No EGLConfig")

        eglContext = EGL14.eglCreateContext(
            eglDisplay,
            eglConfig,
            EGL14.EGL_NO_CONTEXT,
            intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE),
            0
        )
        check(eglContext != EGL14.EGL_NO_CONTEXT) { "eglCreateContext failed" }

        dummySurface = EGL14.eglCreatePbufferSurface(
            eglDisplay,
            eglConfig,
            intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE),
            0
        )
        EGL14.eglMakeCurrent(eglDisplay, dummySurface, dummySurface, eglContext)

        program = GlShaderProgram.buildProgram(
            GlShaderProgram.VERTEX_SHADER,
            GlShaderProgram.FRAGMENT_SHADER_OES
        )
        handles = UniformHandles(program)

        val texIds = IntArray(1)
        GLES20.glGenTextures(1, texIds, 0)
        oesTextureId = texIds[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTextureId)
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES20.GL_TEXTURE_MIN_FILTER,
            GLES20.GL_LINEAR
        )
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES20.GL_TEXTURE_MAG_FILTER,
            GLES20.GL_LINEAR
        )
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES20.GL_TEXTURE_WRAP_S,
            GLES20.GL_CLAMP_TO_EDGE
        )
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
            GLES20.GL_TEXTURE_WRAP_T,
            GLES20.GL_CLAMP_TO_EDGE
        )
    }

    override fun onInputSurface(request: SurfaceRequest) {
        if (isReleased || eglContext == EGL14.EGL_NO_CONTEXT) {
            request.willNotProvideSurface()
            return
        }
        val surfaceTexture = SurfaceTexture(oesTextureId).apply {
            setDefaultBufferSize(request.resolution.width, request.resolution.height)
        }
        val inputSurface = Surface(surfaceTexture)
        request.provideSurface(inputSurface, executor) {
            surfaceTexture.setOnFrameAvailableListener(null)
            surfaceTexture.release()
            inputSurface.release()
        }
        surfaceTexture.setOnFrameAvailableListener({ st ->
            drawFrame(st)
        }, glHandler)
    }

    override fun onOutputSurface(surfaceOutput: SurfaceOutput) {
        if (isReleased || eglContext == EGL14.EGL_NO_CONTEXT) {
            surfaceOutput.close()
            return
        }
        destroyOutputSurface()
        val surface = surfaceOutput.getSurface(executor) {
            destroyOutputSurface()
            surfaceOutput.close()
        }
        this.outputSurface = surfaceOutput
        this.currentOutputSurface = surface
        val cfg = eglConfig ?: return
        outputEglSurface = EGL14.eglCreateWindowSurface(
            eglDisplay,
            cfg,
            surface,
            intArrayOf(EGL14.EGL_NONE),
            0
        )
    }

    private fun drawFrame(surfaceTexture: SurfaceTexture) {
        if (isReleased || eglDisplay == EGL14.EGL_NO_DISPLAY) return
        try {
            surfaceTexture.updateTexImage()
        } catch (_: Throwable) {
            return
        }
        val outSurface = outputSurface ?: return
        if (outputEglSurface == EGL14.EGL_NO_SURFACE) return

        if (!EGL14.eglMakeCurrent(eglDisplay, outputEglSurface, outputEglSurface, eglContext)) {
            return
        }

        surfaceTexture.getTransformMatrix(textureTransform)
        outSurface.updateTransformMatrix(surfaceTransform, textureTransform)

        GLES20.glViewport(0, 0, outSurface.size.width, outSurface.size.height)
        GLES20.glUseProgram(program)

        val h = handles ?: return
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTextureId)
        GLES20.glUniform1i(h.uTexture, 0)
        GLES20.glUniformMatrix4fv(h.uTexMatrix, 1, false, surfaceTransform, 0)
        h.bindUniforms(currentUniforms)

        quadBuffer.position(0)
        GLES20.glEnableVertexAttribArray(h.aPosition)
        GLES20.glVertexAttribPointer(h.aPosition, 2, GLES20.GL_FLOAT, false, 0, quadBuffer)

        texBuffer.position(0)
        GLES20.glEnableVertexAttribArray(h.aTexCoord)
        GLES20.glVertexAttribPointer(h.aTexCoord, 2, GLES20.GL_FLOAT, false, 0, texBuffer)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        EGLExt.eglPresentationTimeANDROID(
            eglDisplay,
            outputEglSurface,
            surfaceTexture.timestamp
        )
        EGL14.eglSwapBuffers(eglDisplay, outputEglSurface)
    }

    private fun destroyOutputSurface() {
        if (outputEglSurface != EGL14.EGL_NO_SURFACE && eglDisplay != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(eglDisplay, dummySurface, dummySurface, eglContext)
            EGL14.eglDestroySurface(eglDisplay, outputEglSurface)
            outputEglSurface = EGL14.EGL_NO_SURFACE
        }
        currentOutputSurface = null
        outputSurface = null
    }

    fun release() {
        if (isReleased) return
        isReleased = true
        glHandler.post {
            destroyOutputSurface()
            if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(
                    eglDisplay,
                    EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_CONTEXT
                )
                if (program != 0) GLES20.glDeleteProgram(program)
                if (oesTextureId != 0) GLES20.glDeleteTextures(1, intArrayOf(oesTextureId), 0)
                if (dummySurface != EGL14.EGL_NO_SURFACE) {
                    EGL14.eglDestroySurface(eglDisplay, dummySurface)
                }
                if (eglContext != EGL14.EGL_NO_CONTEXT) {
                    EGL14.eglDestroyContext(eglDisplay, eglContext)
                }
                EGL14.eglTerminate(eglDisplay)
                eglDisplay = EGL14.EGL_NO_DISPLAY
                eglContext = EGL14.EGL_NO_CONTEXT
            }
            glThread.quitSafely()
        }
    }
}

/**
 * Offscreen GPU Bitmap renderer using the exact same GLSL ES 2.0 shader math for high-resolution
 * photo export and editor preview. Falls back cleanly to hardware-accelerated Canvas ColorMatrix
 * if EGL offscreen context is unavailable (e.g., headless JVM tests).
 */
object OffscreenGlPhotoRenderer {

    fun render(source: Bitmap, uniforms: ShaderUniforms): Bitmap {
        if (uniforms.isIdentity) {
            return source.copy(Bitmap.Config.ARGB_8888, false)
        }
        return try {
            renderWithEgl(source, uniforms)
        } catch (t: Throwable) {
            Log.w("LuminaGl", "Offscreen EGL failed, using Canvas fallback", t)
            renderWithCanvasFallback(source, uniforms)
        }
    }

    private fun renderWithEgl(source: Bitmap, uniforms: ShaderUniforms): Bitmap {
        val width = source.width
        val height = source.height
        val eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        check(eglDisplay != EGL14.EGL_NO_DISPLAY) { "No EGL display" }
        val version = IntArray(2)
        check(EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) { "eglInitialize failed" }

        var eglContext = EGL14.EGL_NO_CONTEXT
        var pbuffer = EGL14.EGL_NO_SURFACE
        var program = 0
        val texIds = IntArray(1)
        try {
            val attribs = intArrayOf(
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            check(EGL14.eglChooseConfig(eglDisplay, attribs, 0, configs, 0, 1, numConfigs, 0))
            val config = configs[0] ?: error("No EGL config")

            eglContext = EGL14.eglCreateContext(
                eglDisplay,
                config,
                EGL14.EGL_NO_CONTEXT,
                intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE),
                0
            )
            check(eglContext != EGL14.EGL_NO_CONTEXT)

            pbuffer = EGL14.eglCreatePbufferSurface(
                eglDisplay,
                config,
                intArrayOf(EGL14.EGL_WIDTH, width, EGL14.EGL_HEIGHT, height, EGL14.EGL_NONE),
                0
            )
            check(pbuffer != EGL14.EGL_NO_SURFACE)
            check(EGL14.eglMakeCurrent(eglDisplay, pbuffer, pbuffer, eglContext))

            program = GlShaderProgram.buildProgram(
                GlShaderProgram.VERTEX_SHADER,
                GlShaderProgram.FRAGMENT_SHADER_2D
            )
            val h = UniformHandles(program)

            GLES20.glGenTextures(1, texIds, 0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texIds[0])
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, source, 0)

            GLES20.glViewport(0, 0, width, height)
            GLES20.glUseProgram(program)

            val identity = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
            // Flip Y when reading back via glReadPixels so bitmap matches upright orientation
            val flipYTex = floatArrayOf(
                0f, 1f,
                1f, 1f,
                0f, 0f,
                1f, 0f
            )
            val quadBuf = GlShaderProgram.floatBuffer(GlShaderProgram.QUAD_COORDS)
            val texBuf = GlShaderProgram.floatBuffer(flipYTex)

            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texIds[0])
            GLES20.glUniform1i(h.uTexture, 0)
            GLES20.glUniformMatrix4fv(h.uTexMatrix, 1, false, identity, 0)
            h.bindUniforms(uniforms, 1f / max(1, width), 1f / max(1, height))

            GLES20.glEnableVertexAttribArray(h.aPosition)
            GLES20.glVertexAttribPointer(h.aPosition, 2, GLES20.GL_FLOAT, false, 0, quadBuf)
            GLES20.glEnableVertexAttribArray(h.aTexCoord)
            GLES20.glVertexAttribPointer(h.aTexCoord, 2, GLES20.GL_FLOAT, false, 0, texBuf)

            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GLES20.glFinish()

            val pixelBuffer = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder())
            GLES20.glReadPixels(0, 0, width, height, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixelBuffer)
            pixelBuffer.rewind()

            val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            out.copyPixelsFromBuffer(pixelBuffer)
            return out
        } finally {
            if (texIds[0] != 0) GLES20.glDeleteTextures(1, texIds, 0)
            if (program != 0) GLES20.glDeleteProgram(program)
            EGL14.eglMakeCurrent(
                eglDisplay,
                EGL14.EGL_NO_SURFACE,
                EGL14.EGL_NO_SURFACE,
                EGL14.EGL_NO_CONTEXT
            )
            if (pbuffer != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(eglDisplay, pbuffer)
            if (eglContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(eglDisplay, eglContext)
            EGL14.eglTerminate(eglDisplay)
        }
    }

    private fun renderWithCanvasFallback(source: Bitmap, uniforms: ShaderUniforms): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val composeMatrix = FilterMath.toComposeColorMatrix(uniforms)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix(composeMatrix.values))
        }
        canvas.drawBitmap(source, 0f, 0f, paint)
        if (uniforms.vignette > 0.01f) {
            val cx = source.width / 2f
            val cy = source.height / 2f
            val radius = max(cx, cy) * 1.15f
            val alpha = (uniforms.vignette * 170f).toInt().coerceIn(0, 210)
            val vigPaint = Paint().apply {
                shader = RadialGradient(
                    cx, cy, radius,
                    intArrayOf(0x00000000, 0x00000000, (alpha shl 24)),
                    floatArrayOf(0f, 0.48f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, source.width.toFloat(), source.height.toFloat(), vigPaint)
        }
        return out
    }
}
