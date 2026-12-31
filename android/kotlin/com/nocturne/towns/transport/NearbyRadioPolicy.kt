package com.nocturne.towns.transport

import java.net.Inet4Address
import java.net.InetAddress
import java.net.UnknownHostException

/** Pure, conservative address policy; no discovery traffic, DNS, or internet routing. */
object NearbyRadioPolicy {
    private val AP_IFACE=Regex("(?i)(?:wlan|swlan|softap|ap|wifi|wl)[a-z0-9_.:-]*")
    private val IPV4=Regex("[0-9]{1,3}(\\.[0-9]{1,3}){3}")
    @JvmStatic fun numericPrivate(value:String?):Inet4Address {
        require(value!=null&&value.length<=15&&IPV4.matches(value)){"Invalid local IPv4 address"}
        val parts=value.split('.'); val bytes=ByteArray(4)
        for(i in 0..3){val n=parts[i].toInt();require(n<=255&&(parts[i].length==1||parts[i][0]!='0')){"Invalid local IPv4 address"};bytes[i]=n.toByte()}
        try{val a=InetAddress.getByAddress(bytes) as Inet4Address;require(privateIpv4(a)){"Local private IPv4 required"};return a}
        catch(impossible:UnknownHostException){throw AssertionError(impossible)}
    }
    @JvmStatic fun privateIpv4(value:InetAddress?):Boolean {
        if(value !is Inet4Address)return false
        val b=value.address;val x=b[0].toInt() and 255;val y=b[1].toInt() and 255
        return x==10||x==172&&y in 16..31||x==192&&y==168
    }
    @JvmStatic fun usable(value:InetAddress?,prefix:Int):Boolean {
        if(!privateIpv4(value)||prefix !in 8..30)return false
        var ip=0L;for(q in value!!.address)ip=(ip shl 8) or (q.toLong() and 255)
        val hostMask=(1L shl (32-prefix))-1;val host=ip and hostMask
        return host!=0L&&host!=hostMask
    }
    @JvmStatic fun sameSubnet(a:InetAddress?,prefix:Int,b:InetAddress?):Boolean {
        if(!usable(a,prefix)||!usable(b,prefix))return false
        val aa=a!!.address;val bb=b!!.address;var bits=prefix
        for(i in 0..3){val n=minOf(8,bits);if(n==0)break;val mask=(255 shl (8-n)) and 255;if(((aa[i].toInt() xor bb[i].toInt()) and mask)!=0)return false;bits-=n}
        return true
    }
    class Candidate(iface:String?,@JvmField val address:InetAddress?,@JvmField val prefix:Int,
        @JvmField val network:Any?,@JvmField val active:Boolean,@JvmField val localTransport:Boolean){
        @JvmField val iface=iface.orEmpty()
        fun fingerprint()=iface+"/"+address!!.hostAddress
    }
    /** Confirmed Android Wi-Fi/Ethernet only; ambiguity fails closed. */
    @JvmStatic fun chooseLan(all:Collection<Candidate?>,peer:InetAddress?):Candidate? {
        val eligible=all.filterNotNull().filter{it.localTransport&&it.network!=null&&usable(it.address,it.prefix)&&
            (peer==null||(it.address!=peer&&sameSubnet(it.address,it.prefix,peer)))}
        val active=eligible.filter{it.active}
        return if(active.size==1)active[0] else if(active.isEmpty())eligible.singleOrNull() else null
    }
    /** Only a unique newly appeared private Wi-Fi/AP address outside the baseline and managed networks. */
    @JvmStatic fun chooseNewHotspot(enumerated:Collection<Candidate?>,baseline:Set<String>,managedIfaces:Set<String>):Candidate?=
        enumerated.filterNotNull().filter{usable(it.address,it.prefix)&&it.fingerprint() !in baseline&&it.iface !in managedIfaces&&AP_IFACE.matches(it.iface)}.singleOrNull()
}
