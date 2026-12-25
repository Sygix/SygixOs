/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

import java.lang.reflect.Proxy
import java.net.URLClassLoader
import java.util.Properties

val testedSdk = 34

fun androidJar(robolectric: Set<File>): String {
    val urls = robolectric.map { it.toURI().toURL() }
    return URLClassLoader(urls.toTypedArray(), ClassLoader.getPlatformClassLoader()).use { loader ->
        var requested = ""
        val resolver = loader.loadClass("org.robolectric.internal.dependency.DependencyResolver")
        val recorder = Proxy.newProxyInstance(loader, arrayOf(resolver)) { _, _, arguments ->
            requested = arguments.single().let { it.javaClass.getMethod("getShortName").invoke(it) as String }
            urls.first()
        }
        val provider = loader.loadClass("org.robolectric.plugins.DefaultSdkProvider").getConstructor(resolver).newInstance(recorder)
        val sdks = provider.javaClass.getMethod("getSdks").invoke(provider) as Collection<*>
        val sdk = loader.loadClass("org.robolectric.pluginapi.Sdk")
        sdk.getMethod("getJarPath").invoke(sdks.single { sdk.getMethod("getApiLevel").invoke(it) == testedSdk })
        requested
    }
}

val robolectricRuntime = configurations.create("robolectricRuntime") {
    isCanBeConsumed = false
    attributes {
        attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
        attribute(TargetJvmEnvironment.TARGET_JVM_ENVIRONMENT_ATTRIBUTE, objects.named(TargetJvmEnvironment.ANDROID))
    }
}
dependencies {
    robolectricRuntime(project.the<VersionCatalogsExtension>().named("libs").findLibrary("robolectric").get())
}
val robolectricSdk = configurations.create("robolectricSdk") {
    isCanBeConsumed = false
    isTransitive = false
    dependencies.addLater(provider { project.dependencies.create(androidJar(robolectricRuntime.files)) })
}

val robolectricIndex = tasks.register("robolectricIndex") {
    val jars = robolectricSdk.incoming.artifacts.resolvedArtifacts.map { artifacts ->
        artifacts.associate { it.id.componentIdentifier.displayName to it.file.absolutePath }
    }
    val index = layout.buildDirectory.file("robolectric/robolectric-deps.properties")
    inputs.property("jars", jars)
    outputs.file(index)
    doLast { index.get().asFile.outputStream().use { Properties().apply { putAll(jars.get()) }.store(it, null) } }
}
tasks.withType<Test>().configureEach {
    dependsOn(robolectricIndex)
    systemProperty("robolectric-deps.properties", layout.buildDirectory.file("robolectric/robolectric-deps.properties").get().asFile.path)
}
