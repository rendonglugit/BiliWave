package com.biliwave.core.network.platform

import platform.Foundation.NSDate
import platform.Foundation.timeIntervalSince1970

actual fun currentEpochSeconds(): Long = NSDate().timeIntervalSince1970.toLong()
