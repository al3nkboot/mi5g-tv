package tv.cleanyour.android.platform

import android.content.Context
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.x509.X509V3CertificateGenerator
import org.conscrypt.Conscrypt
import tv.mi5g.adb.pairing.PairingTls
import tv.mi5g.adb.pairing.PairingTlsFactory
import tv.mi5g.adb.pairing.SocketPairingTls
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.math.BigInteger
import java.net.InetSocketAddress
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.SecureRandom
import java.security.Security
import java.security.cert.Certificate
import java.security.cert.X509Certificate
import java.util.Date
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

class AndroidPairingTls(private val context: Context) : PairingTlsFactory {
    override fun connect(host: String, port: Int): PairingTls {
        val provider = Conscrypt.newProvider()
        val sslContext = SSLContext.getInstance("TLSv1.3", provider)
        val keyManagers = keyManagerFactory(context).keyManagers
        val trustAll = arrayOf<TrustManager>(object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = Unit
            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) = Unit
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        })
        sslContext.init(keyManagers, trustAll, null)
        val socket = sslContext.socketFactory.createSocket() as javax.net.ssl.SSLSocket
        socket.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
        socket.soTimeout = CONNECT_TIMEOUT_MS
        socket.startHandshake()
        return SocketPairingTls(socket) { label, length ->
            Conscrypt.exportKeyingMaterial(socket, label.toString(Charsets.UTF_8), null, length)
        }
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 20_000
        private val STORE_PASSWORD = "pairing".toCharArray()
        private val lock = Any()

        fun labelAsString(label: ByteArray): String = label.toString(Charsets.UTF_8)

        private fun keyManagerFactory(context: Context): KeyManagerFactory = synchronized(lock) {
            val file = File(context.filesDir, STORE_FILE)
            if (!file.exists()) generate(context, file)
            val keyStore = KeyStore.getInstance("PKCS12").apply {
                FileInputStream(file).use { load(it, STORE_PASSWORD) }
            }
            KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply {
                init(keyStore, STORE_PASSWORD)
            }
        }

        private const val STORE_FILE = "pairing-tls.p12"

        private fun generate(context: Context, file: File) {
            Security.addProvider(BouncyCastleProvider())
            val keyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048, SecureRandom()) }.generateKeyPair()
            val now = Date()
            val notAfter = Date(now.time + 3650L * 24 * 60 * 60 * 1000)
            val generator = X509V3CertificateGenerator()
            generator.setSerialNumber(BigInteger.valueOf(System.currentTimeMillis()))
            generator.setIssuerDN(javax.security.auth.x500.X500Principal("CN=cleanyourtv pairing"))
            generator.setNotBefore(now)
            generator.setNotAfter(notAfter)
            generator.setSubjectDN(javax.security.auth.x500.X500Principal("CN=cleanyourtv pairing"))
            generator.setPublicKey(keyPair.public)
            generator.setSignatureAlgorithm("SHA256withRSA")
            val certificate = generator.generate(keyPair.private, "BC")
            val keyStore = KeyStore.getInstance("PKCS12").apply { load(null, null) }
            keyStore.setKeyEntry("pairing", keyPair.private, STORE_PASSWORD, arrayOf<Certificate>(certificate))
            FileOutputStream(file).use { keyStore.store(it, STORE_PASSWORD) }
        }
    }
}

typealias AndroidPairingTlsFactory = AndroidPairingTls
