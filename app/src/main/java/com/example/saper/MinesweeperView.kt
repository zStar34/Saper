package com.example.saper

import android.content.Context
import android.graphics.*
import android.icu.text.ListFormatter
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.core.content.ContextCompat
import kotlin.random.Random
import kotlin.time.Duration

enum class GameDifficulty(val rows: Int, val cols: Int, val minesCount: Int) {
    EASY(8, 8, 10),
    MEDIUM(10, 10, 15),
    HARD(20, 20, 99)
}
class MinesweeperView(context: Context, attrs: AttributeSet?) :
    SurfaceView(context, attrs),
    Runnable {

    //1. Настройка игрового поля
    private var currentDifficulty = GameDifficulty.MEDIUM
    private var ROWS = currentDifficulty.rows
    private var COLS = currentDifficulty.cols
    private var MINES_COUNT = currentDifficulty.minesCount
    private var isTimeAttackMode = false  // Включен ли режим на время
    private var timeRemaining = 0L         // Оставшееся время в миллисекундах
    private var lastTimeCheck = 0L         // Для подсчета тиков таймера
    private var isModeSelected = false     // Выбрал ли игрок режим для текущего раунда

    // Кнопки выбора режима на Canvas
    private val btnNormalModeRect = RectF()
    private val btnTimeModeRect = RectF()

    private val btnEasyRect = RectF()
    private val btnMediumRect = RectF()
    private val btnHardRect = RectF()

    private val menuBtnPaint = Paint().apply { color = Color.parseColor("#444444"); style = Paint.Style.FILL }
    private val menuBtnActivePaint = Paint().apply { color = Color.parseColor("#2E7D32"); style = Paint.Style.FILL }
    private val menuTextPaint = Paint().apply {
        color = Color.WHITE; textSize = 35f; isAntiAlias = true; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD
    }


    private lateinit var board: Array<Array<Cell>>
    private var isFirstMove = true
    private var isGameOver = false
    private var isWon = false

    // Размеры для адаптивной отрисовки под экран смартфона
    private var cellSize = 0f
    private var gridLeft = 0f
    private var gridTop = 0f

    //2. Кисти для графики
    private val gridPaint = Paint().apply {
        color = Color.DKGRAY
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }
    private val closedCellPaint = Paint().apply { color = Color.LTGRAY; style = Paint.Style.FILL }
    private val openedCellPaint = Paint().apply { color = Color.WHITE; style = Paint.Style.FILL }
    private val mineCellPaint = Paint().apply { color = Color.RED; style = Paint.Style.FILL }

    private val textPaint = Paint().apply {
        color = Color.BLACK
        textSize = 50f
        isAntiAlias = true
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }
    private val statusPaint = Paint().apply {
        color = Color.WHITE
        textSize = 55f
        isAntiAlias = true
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }

    // Поток игрового цикла
    private var thread: Thread? = null
    private var isRunning = false

    //3. Инициализация и системные колбэки
    init {
        initBoard()
        post { calculateDimensions()
        startGame()}

        holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) { startGame() }
            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) { calculateDimensions()}
            override fun surfaceDestroyed(holder: SurfaceHolder) { stopGame() }
        })
    }

    private fun initBoard() {
        isFirstMove = true
        isGameOver = false
        isWon = false
        isModeSelected = false // Сбрасываем выбор режима при старте нового раунда
        board = Array(ROWS) { r -> Array(COLS) { c -> Cell(row = r, col = c) } }
    }

    private fun calculateDimensions() {
        if (width == 0 || height == 0) return

        val menuMargin = 30f
        val btnWidth = (width - (menuMargin * 4)) / 3f
        val btnTop = 100f
        val btnBottom = 190f

        btnEasyRect.set(menuMargin, btnTop, menuMargin + btnWidth, btnBottom)
        btnMediumRect.set(menuMargin * 2 + btnWidth, btnTop, menuMargin * 2 + btnWidth * 2, btnBottom)
        btnHardRect.set(menuMargin * 3 + btnWidth * 2, btnTop, menuMargin * 3 + btnWidth * 3, btnBottom)

        val availableHeight = height - 250f
        val maxCellWidth = (width * 0.95f) / COLS
        val maxCellHeight = (availableHeight * 0.90f) / ROWS
        cellSize = minOf(maxCellWidth, maxCellHeight)

        textPaint.textSize = cellSize * 0.6f
        gridLeft = (width - (cellSize * COLS)) / 2f
        gridTop = 240f + (availableHeight - (cellSize * ROWS)) / 2f

        val centerX = width / 2f
        val centerY = height / 2f
        btnNormalModeRect.set(centerX - 280f, centerY - 150f, centerX - 20f, centerY + 10f)
        btnTimeModeRect.set(centerX + 20f, centerY - 150f, centerX + 280f, centerY + 10f)

    }


    private fun startGame(){
        if (thread == null) {
            isRunning = true
            thread = Thread(this)
            thread?.start()
        }
    }

    private fun stopGame(){
        isRunning = false
        try { thread?.join() } catch (e: InterruptedException) { e.printStackTrace() }
        thread = null
    }

    override fun run() {
        while (isRunning) {
            // Логика таймера обратного отсчета
            if (isModeSelected && isTimeAttackMode && !isFirstMove && !isGameOver && !isWon) {
                val currentTime = System.currentTimeMillis()
                if (lastTimeCheck > 0) {
                    val diff = currentTime - lastTimeCheck
                    timeRemaining -= diff
                    if (timeRemaining <= 0) {
                        timeRemaining = 0
                        isGameOver = true // Время вышло — проигрыш
                    }
                }
                lastTimeCheck = currentTime
            } else {
                lastTimeCheck = 0 // Сбрасываем чек-поинт времени, если игра на паузе или не началась
            }

            draw()
            try { Thread.sleep(32) } catch (e: InterruptedException) { e.printStackTrace() }
        }
    }
    private fun generateMines(startRow: Int, startCol: Int){
        var placedMines = 0
        while (placedMines < MINES_COUNT) {
            val r = Random.nextInt(ROWS)
            val c = Random.nextInt(COLS)
            if (!board[r][c].isMine && !(r == startRow && c == startCol)){
                board[r][c].isMine = true
                placedMines++
            }
        }
        for (r in 0 until ROWS){
            for (c in 0 until COLS){
                if (!board[r][c].isMine)  board[r][c].countMinesAround = countNeighborsWithMines(r, c)
            }
        }
    }

    private fun countNeighborsWithMines(row: Int, col: Int): Int {
        var count = 0
        for (dr in -1..1) {
            for (dc in -1..1) {
                val nr = row + dr
                val nc = col + dc
                if (nr in 0 until ROWS && nc in 0 until COLS && board[nr][nc].isMine) count++
            }
        }
        return count
    }

    private fun openCellRecursive(row: Int, col: Int) {
        if (row !in 0 until ROWS || col !in 0 until COLS) return
        val cell = board[row][col]
        if (cell.isOpened || cell.isFlagged || cell.isMine) return
        cell.isOpened = true
        if (cell.countMinesAround == 0) {
            for (dr in -1..1) {
                for (dc in -1..1) openCellRecursive(row + dr, col + dc)
            }
        }
    }

    private fun checkWinCondition() {
        var unrevealedSafeCells = 0
        for (r in 0 until ROWS) {
            for (c in 0 until COLS) {
                if (!board[r][c].isMine && !board[r][c].isOpened) unrevealedSafeCells++
            }
        }
        if (unrevealedSafeCells == 0){
            isWon = true
            isGameOver = true
        }
    }

    private fun revealAllMines(){
        for (r in 0 until ROWS) {
            for (c in 0 until COLS) {
                if (board[r][c].isMine) board[r][c].isOpened = true
            }
        }
    }

    private fun updateDifficulty(difficulty: GameDifficulty) {
        currentDifficulty = difficulty
        ROWS = difficulty.rows
        COLS = difficulty.cols
        MINES_COUNT = difficulty.minesCount
        initBoard()
        calculateDimensions()
    }


    private fun draw(){
        val holder = holder ?: return
        val canvas = holder.lockCanvas() ?: return

        canvas.drawColor(Color.parseColor("#222222"))

        if (isFirstMove || isGameOver || isWon) {
            val textMenuY = btnEasyRect.centerY() + 12f

            canvas.drawRoundRect(
                btnEasyRect,
                15f,
                15f,
                if (currentDifficulty == GameDifficulty.EASY) menuBtnActivePaint else menuBtnPaint
            )
            canvas.drawText("9x9 (10)", btnEasyRect.centerX(), textMenuY, menuTextPaint)

            canvas.drawRoundRect(
                btnMediumRect,
                15f,
                15f,
                if (currentDifficulty == GameDifficulty.MEDIUM) menuBtnActivePaint else menuBtnPaint
            )
            canvas.drawText("16x16 (40)", btnMediumRect.centerX(), textMenuY, menuTextPaint)

            canvas.drawRoundRect(
                btnHardRect,
                15f,
                15f,
                if (currentDifficulty == GameDifficulty.HARD) menuBtnActivePaint else menuBtnPaint
            )
            canvas.drawText("22x22 (99)", btnHardRect.centerX(), textMenuY, menuTextPaint)
        }


        val statusText = when {
            isWon -> " 🎉 Вы сбили ФПВ Дрон 🎉"
            isGameOver && isTimeAttackMode && timeRemaining <= 0L -> " ⏳ Время вышло! На вас упали обломки ⏳"
            isGameOver -> " 💥 На вас упали обломки ФПВ Дрона 💥"
            else -> {
                if (isTimeAttackMode && isModeSelected) {
                    val totalSeconds = timeRemaining / 1000
                    val minutes = totalSeconds / 60
                    val seconds = totalSeconds % 60
                    String.format("⏱️ %02d:%02d | Бомб: %d", minutes, seconds, MINES_COUNT)
                } else {
                    "Бомб: $MINES_COUNT | Зажатие: 🚩"
                }
            }
        }

        val statusY = 190f + (gridTop - 190f) / 2f + 15f
        canvas.drawText(statusText, width / 2f, statusY, statusPaint)


        for(r in 0 until ROWS) {
            for(c in 0 until COLS){
                val cell = board[r][c]
                val left = gridLeft + c * cellSize
                val top = gridTop + r * cellSize
                val right = left + cellSize
                val bottom = top + cellSize

                val paint = when {
                    cell.isOpened && cell.isMine -> mineCellPaint
                    cell.isOpened -> openedCellPaint
                    else -> closedCellPaint
                }

                canvas.drawRect(left + 2f, top + 2f, right - 2f, bottom - 2f, paint)
                canvas.drawRect(left,top,right,bottom,gridPaint)

                if (cell.isOpened) {
                    if (cell.isMine) {
                        canvas.drawText("💣", left + cellSize / 2f, top + cellSize / 2f + 18f, textPaint)
                    } else if (cell.countMinesAround > 0) {
                        textPaint.color = when (cell.countMinesAround) {
                            1 -> Color.BLUE
                            2 -> Color.parseColor("#388E3C")
                            3 -> Color.RED
                            4 -> Color.parseColor("#7B1FA2")
                            else -> Color.BLACK
                        }
                        canvas.drawText(cell.countMinesAround.toString(), left + cellSize / 2f, top + cellSize / 2f + 18f, textPaint)
                    }
                } else if (cell.isFlagged) {
                    canvas.drawText("🚩", left + cellSize / 2f, top + cellSize / 2f + 18f, textPaint)
                }
            }
        }
        if (isGameOver) {
            val btnLeft = width / 2f - 250f
            val btnTop = gridTop + (ROWS * cellSize) + 80f
            val btnRight = width / 2f + 250f
            val btnBottom = btnTop + 120f

            val btnPaint = Paint().apply {color = Color.GRAY; style = Paint.Style.FILL}
            canvas.drawRect(btnLeft, btnTop, btnRight, btnBottom, btnPaint)

            val btnTextPaint = Paint().apply {
                color = Color.WHITE; textSize = 45f; isAntiAlias = true; textAlign = Paint.Align.CENTER
            }
            canvas.drawText("Начать заново", width / 2f, btnTop + 75f, btnTextPaint)
        }

        if (!isModeSelected) {
            // Затемняем игровое поле
            val overlayPaint = Paint().apply { color = Color.parseColor("#CC111111"); style = Paint.Style.FILL }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), overlayPaint)

            // Заголовок меню выбора
            val menuTitlePaint = Paint().apply {
                color = Color.WHITE; textSize = 50f; isAntiAlias = true; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD
            }
            canvas.drawText("ВЫБЕРИТЕ РЕЖИМ", width / 2f, btnNormalModeRect.top - 80f, menuTitlePaint)

            // Кнопка Обычного режима
            canvas.drawRoundRect(btnNormalModeRect, 20f, 20f, menuBtnPaint)
            canvas.drawText("Обычный", btnNormalModeRect.centerX(), btnNormalModeRect.centerY() + 15f, menuTextPaint)

            // Кнопка Режима на время
            val timeBtnPaint = Paint().apply { color = Color.parseColor("#A36200"); style = Paint.Style.FILL }
            canvas.drawRoundRect(btnTimeModeRect, 20f, 20f, timeBtnPaint)
            canvas.drawText("На время", btnTimeModeRect.centerX(), btnTimeModeRect.centerY() + 15f, menuTextPaint)
        }

        holder.unlockCanvasAndPost(canvas)
    }

    private var touchStarTime = 0L

    override fun onTouchEvent(event: MotionEvent?): Boolean {
        val x = event?.x ?: return true
        val y = event.y ?: return true

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                touchStarTime = System.currentTimeMillis()
                return true
            }

            MotionEvent.ACTION_UP -> {
                // Вставьте в начало MotionEvent.ACTION_UP:
                if (!isModeSelected) {
                    if (btnNormalModeRect.contains(x, y)) {
                        isTimeAttackMode = false
                        isModeSelected = true
                        return true
                    }
                    if (btnTimeModeRect.contains(x, y)) {
                        isTimeAttackMode = true
                        // Выделяем масштабируемое время под размер поля
                        timeRemaining = when (currentDifficulty) {
                            GameDifficulty.EASY -> 60 * 1000L      // 1 минута
                            GameDifficulty.MEDIUM -> 300 * 1000L   // 5 минут
                            GameDifficulty.HARD -> 900 * 1000L     // 15 минут
                        }
                        isModeSelected = true
                        return true
                    }
                    return true // Блокируем любые другие нажатия на поле, пока режим не выбран
                }

                if (btnEasyRect.contains(x, y)) { updateDifficulty(GameDifficulty.EASY); return true }
                if (btnMediumRect.contains(x, y)) { updateDifficulty(GameDifficulty.MEDIUM); return true }
                if (btnHardRect.contains(x, y)) { updateDifficulty(GameDifficulty.HARD); return true }

                val touchDuration = System.currentTimeMillis() - touchStarTime

                if (isGameOver) {
                    val btnTop = gridTop + (ROWS * cellSize) + 80f
                    val btnBottom = btnTop + 120f
                    if (x in (width / 2f - 250f)..(width / 2f + 250f) && y in btnTop..btnBottom){
                        initBoard()
                        return true
                    }
                }
                val c = ((x - gridLeft) / cellSize).toInt()
                val r = ((y - gridTop) / cellSize).toInt()
                if (r !in 0 until ROWS || c !in 0 until COLS || isGameOver) return true
                if (touchDuration > 400) {
                    val cell = board[r][c]
                    if (!cell.isOpened){
                        cell.isFlagged = !cell.isFlagged
                    }
                } else {
                    val cell = board[r][c]
                    if (cell.isFlagged || cell.isOpened) return true

                    if (isFirstMove) {
                        generateMines(r, c)
                        isFirstMove = false
                    }

                    if (cell.isMine) {
                        revealAllMines()
                        isGameOver = true
                    } else {
                        openCellRecursive(r, c)
                        checkWinCondition()
                    }
                }
            }
        }
        return true
    }

}