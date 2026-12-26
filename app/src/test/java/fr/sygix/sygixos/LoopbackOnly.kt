/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.sygixos

import java.net.InetAddress
import java.net.UnknownHostException
import java.net.spi.InetAddressResolver
import java.net.spi.InetAddressResolver.LookupPolicy
import java.net.spi.InetAddressResolverProvider
import java.util.stream.Stream

class LoopbackOnly : InetAddressResolverProvider() {
    override fun name() = "loopback-only"

    override fun get(configuration: Configuration) = object : InetAddressResolver {
        private val local = configuration.builtinResolver()

        override fun lookupByName(host: String, lookupPolicy: LookupPolicy): Stream<InetAddress> =
            if (host == "localhost" || host == configuration.lookupLocalHostName()) local.lookupByName(host, lookupPolicy)
            else throw UnknownHostException("Tests have no network: $host")

        override fun lookupByAddress(addr: ByteArray): String =
            if (InetAddress.getByAddress(addr).isLoopbackAddress) local.lookupByAddress(addr)
            else throw UnknownHostException("Tests have no network")
    }
}
