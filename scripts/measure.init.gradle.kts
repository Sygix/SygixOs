/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

class Usage {
    private val running = AtomicBoolean()
    private val lowest = AtomicLong()
    private var startedAt = 0L
    private var busyAt = 0L

    private fun busy() = File("/proc/stat").useLines { it.first() }.split(" ").filter(String::isNotBlank).drop(1).take(3).sumOf(String::toLong)
    private fun available() = File("/proc/meminfo").useLines { lines -> lines.first { it.startsWith("MemAvailable") } }.filter(Char::isDigit).toLong() / 1024

    fun start() {
        startedAt = System.nanoTime()
        busyAt = busy()
        lowest.set(available())
        running.set(true)
        Thread {
            while (running.get()) {
                lowest.accumulateAndGet(available(), ::minOf)
                Thread.sleep(500)
            }
        }.apply { isDaemon = true }.start()
    }

    fun stop(name: String) {
        running.set(false)
        println("MEASURE $name ${(System.nanoTime() - startedAt) / 1_000_000_000} s, processor ${(busy() - busyAt) / 100} s, lowest free memory ${lowest.get()} MB")
    }
}

val plan = System.getProperty("measure").split(",")
val light = listOf("-XX:TieredStopAtLevel=1", "-XX:ReservedCodeCacheSize=256m")

gradle.projectsEvaluated {
    rootProject.project(":app").run {
        val origin = tasks.named<Test>("testDebugUnitTest").get()
        val steps = plan.mapIndexed { index, spec ->
            val usage = Usage()
            tasks.register<Test>("measure$index-$spec") {
                testClassesDirs = origin.testClassesDirs
                classpath = origin.classpath
                maxParallelForks = spec.first().digitToInt()
                if (spec.endsWith("light")) jvmArgs(light)
                outputs.upToDateWhen { false }
                doFirst { usage.start() }
                doLast { usage.stop(spec) }
            }
        }
        steps.zipWithNext { before, after -> after.configure { mustRunAfter(before) } }
        tasks.register("measure") { dependsOn(steps) }
    }
}
