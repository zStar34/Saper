package com.example.saper

data class Cell(
    val row: Int,
    val col: Int,
    var isMine: Boolean = false,
    var countMinesAround: Int = 0,
    var isOpened: Boolean = false,
    var isFlagged: Boolean = false
)
