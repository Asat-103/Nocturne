package com.pocketgrimoire.v2.nativeapp

import java.io.File
import java.util.Base64
import java.util.Random
import kotlin.system.measureTimeMillis

object SetupPolicy08 {
    private var checks=0
    private fun assert(value:Boolean,what:String){checks++;check(value){what}}
    private fun split(n:Int):IntArray {
        val x=n.coerceAtMost(15)
        val b=when{ x<=6->intArrayOf(3,x-5,1,1);x<=9->intArrayOf(5,x-7,1,1);x<=12->intArrayOf(7,x-10,2,1);else->intArrayOf(9,x-13,3,1)}
        return b+(n-15).coerceAtLeast(0)
    }
    private fun r(id:String,team:String,ability:String="Each night, choose a player: you learn their alignment.",setup:Boolean=false)=SetupPolicy.Role(id,id,team,ability,setup)
    private fun counts(bag:List<SetupPolicy.Role>)=SetupBagPlanner.TEAMS.map{t->bag.count{it.team==t}}.toIntArray()
    @JvmStatic fun main(args:Array<String>) {
        val decoder=Base64.getDecoder()
        val all=File(args.single()).readLines().map{
            val p=it.split('\t');SetupPolicy.Role(p[0],String(decoder.decode(p[1])),p[2],String(decoder.decode(p[4])),p[3]=="1") to p[5]
        }
        assert(all.size==181,"official fixture count")
        val by=all.map{it.first}.associateBy{it.id}
        fun role(id:String)=by.getValue(id)
        fun parsed(id:String)=SetupPolicy.parse(role(id))
        all.forEach{(role,_)->val rule=SetupPolicy.parse(role);assert(rule.deltas.isNotEmpty(),"no deltas ${role.id}")}
        assert(parsed("baron").deltas==setOf(2),"baron")
        assert(parsed("fanggu").deltas==setOf(1),"fang gu")
        assert(parsed("vigormortis").deltas==setOf(-1),"vigormortis")
        assert(parsed("godfather").deltas==setOf(-1,1)&&parsed("godfather").autoSafe,"godfather alternatives")
        assert(parsed("balloonist").deltas==setOf(0,1)&&parsed("balloonist").autoSafe,"balloonist alternatives")
        assert(parsed("hermit").deltas==setOf(0,-1)&&parsed("hermit").autoSafe,"hermit alternatives")
        assert(parsed("sentinel").deltas==setOf(0,-1,1),"Sentinel range")
        assert(parsed("choirboy").required==setOf("king"),"choirboy partner")
        assert(parsed("huntsman").required==setOf("damsel"),"huntsman partner")
        assert(parsed("villageidiot").autoSafe,"village idiot default 0 extras")
        assert(parsed("summoner").noDemon&&!parsed("summoner").autoSafe,"summoner")
        assert(parsed("lilmonsta").noDemon&&parsed("lilmonsta").minions==1&&!parsed("lilmonsta").autoSafe,"lil monsta")
        assert(parsed("lordoftyphon").minions==1&&!parsed("lordoftyphon").autoSafe,"lord")
        assert(parsed("atheist").noEvil,"atheist")
        assert(parsed("xaan").absoluteOutsiders&&!parsed("xaan").autoSafe,"Xaan")
        assert(parsed("kazali").deltas.size==31&&!parsed("kazali").autoSafe,"Kazali")
        for(id in listOf("loric","drunk","lunatic","marionette","legion","bountyhunter"))if(by.containsKey(id))assert(!parsed(id).autoSafe,"special manual $id")
        assert(SetupPolicy.parse(r("unknown","minion","[A special rule]",true)).manual.isNotEmpty(),"unknown clause remains manual")
        val synthetic=r("newrole","minion","A new role. [+2 Outsiders]",true)
        val a=SetupPolicy.target(split(11),0,listOf(synthetic),intArrayOf(0,0,0,0,0))
        assert(a.contentEquals(intArrayOf(5,3,2,1,0)),"generic future fixed role")
        assert(SetupPolicy.target(split(11),0,listOf(role("godfather")),intArrayOf(6,2,2,1,0)).contentEquals(intArrayOf(6,2,2,1,0)),"valid variable actual split")
        assert(SetupPolicy.target(split(11),0,listOf(role("summoner")),intArrayOf(8,1,2,0,0)).contentEquals(intArrayOf(8,1,2,0,0)),"no demon redistribution")
        assert(SetupPolicy.target(split(11),0,listOf(role("lilmonsta")),intArrayOf(7,1,3,0,0)).contentEquals(intArrayOf(7,1,3,0,0)),"lil monsta minion composition")
        assert(SetupPolicy.target(split(11),0,listOf(role("lordoftyphon")),intArrayOf(6,1,3,1,0)).contentEquals(intArrayOf(6,1,3,1,0)),"lord minion composition")
        assert(SetupPolicy.target(split(11),0,listOf(role("atheist")),intArrayOf(10,1,0,0,0)).contentEquals(intArrayOf(10,1,0,0,0)),"atheist only good")
        assert(SetupPolicy.target(split(11),0,listOf(role("xaan")),intArrayOf(5,3,2,1,0)).contentEquals(intArrayOf(5,3,2,1,0)),"xaan manual count")
        val pairPool=listOf(r("tf1","townsfolk"),r("tf2","townsfolk"),role("huntsman"),role("damsel"),r("minion","minion"),r("demon","demon"))
        assert(SetupPolicy.plan(pairPool,split(6),0,emptyList(),emptySet(),Random(1))?.containsAll(listOf("huntsman","damsel"))==true,"required pair found deterministically")
        assert(SetupPolicy.plan(pairPool.filter{it.id!="damsel"},split(5),0,emptyList(),emptySet(),Random(1))==null,"missing partner rejected")
        assert(SetupPolicy.review(role("huntsman"),listOf(role("huntsman"))).isNotEmpty(),"missing partner review")
        var bags=0
        val start=System.nanoTime()
        for(edition in listOf("tb","bmr","snv")){
            val pool=all.filter{it.second==edition||it.first.team=="traveller"}.map{it.first}
            for(n in 5..20)for(seed in 0..7){
                val planned=SetupPolicy.plan(pool,split(n),0,emptyList(),emptySet(),Random(seed.toLong()))?:error("No $edition bag for $n")
                val roles=planned.map{by.getValue(it)}
                assert(planned.size==n&&planned.distinct().size==n,"unique $edition $n")
                val actual=counts(roles)
                assert(SetupPolicy.target(split(n),0,roles,actual).contentEquals(actual),"valid count $edition $n")
                assert(roles.all{SetupPolicy.parse(it).autoSafe},"auto review safety")
                bags++
            }
        }
        val elapsed=(System.nanoTime()-start)/1e6
        println("$bags official edition bags, ${elapsed.toInt()}ms")
        val good=(1..7).map{r("tf$it","townsfolk","You start knowing 1 good player.")}
        val minion=r("min","minion","An evil ability.");val demon=r("demon","demon","Each night, choose a player: they die.")
        val pool=good+listOf(minion,demon)
        var jinx=0;var repeat=0;val diversity=hashSetOf<List<String>>()
        for(seed in 0..59){
            val chosen=SetupPolicy.plan(pool,split(5),0,listOf("tf1","tf2","tf3","min","demon"),setOf(SetupPolicy.pairKey("tf4","min")),Random(seed.toLong()))!!
            if("tf4" in chosen)jinx++
            repeat+=chosen.count{it in listOf("tf1","tf2","tf3")}
            diversity+=SetupPolicy.plan(pool,split(5),0,emptyList(),emptySet(),Random(seed.toLong()))!!.sorted()
        }
        assert(jinx<12,"avoid jinx when alternatives exist ($jinx)")
        assert(repeat<80,"reduce repeated roster overlap ($repeat / 180)")
        assert(diversity.size>10,"random choice remains varied (${diversity.size})")
        println("Jinx chosen $jinx/60; prior TF repeated $repeat/180; ${diversity.size} distinct ordinary rosters")
        val official=all.map{it.first}
        val stress=measureTimeMillis{val result=SetupPolicy.plan(official,split(15),0,emptyList(),emptySet(),Random(3));assert(result?.size==15,"full 181-role pool")}
        println("All-181 stress: ${stress}ms")
        println("PASS $checks assertions; all 181 official roles parsed with unsupported rules flagged")
    }
}
