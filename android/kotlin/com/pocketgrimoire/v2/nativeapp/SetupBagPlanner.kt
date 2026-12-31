package com.pocketgrimoire.v2.nativeapp

import java.util.Collections
import java.util.Random
import java.util.regex.Pattern
import kotlin.math.abs

/** Pure conservative setup solver. Complicated rules stay with the Storyteller. */
object SetupBagPlanner {
    @JvmField val TEAMS=arrayOf("townsfolk","outsider","minion","demon","traveller")
    @JvmField val BRACKET=Pattern.compile("\\[([^\\]]+)\\]")
    @JvmField val FIXED=Pattern.compile("^\\s*([+-])\\s*([0-9]{1,2})\\s+outsiders?\\s*\\.?\\s*$",Pattern.CASE_INSENSITIVE)
    @JvmField val DECEPTION=Pattern.compile("(?i)\\byou (?:do not know|don't know|think) you are\\b.{0,100}?(?:\\bbut you are not\\b|\\bthink you are\\b|\\bdo not know you are\\b)")
    private val UNKNOWN_IDENTITY=Pattern.compile("(?i)\\byou (?:do not know|don't know) you are\\b")

    data class Option(val id:String?,val team:String?,val ability:String?,val setup:Boolean) {
        // Preserve Java record-style accessors for existing callers/test fixtures.
        fun id()=id
        fun team()=team
        fun ability()=ability
        fun setup()=setup
    }
    data class Rule(val safe:Boolean,val outsiders:Int) {
        fun safe()=safe
        fun outsiders()=outsiders
    }

    private sealed interface Modifier {
        object None: Modifier
        object Unresolved: Modifier
        data class Fixed(val delta:Int): Modifier
    }
    /** Parse once per option. Distinguish no bracket from an unresolved bracket. */
    private fun modifier(ability:String?):Modifier {
        val match=BRACKET.matcher(ability.orEmpty())
        var delta=0
        var found=false
        while(match.find()) {
            found=true
            val fixed=FIXED.matcher(match.group(1))
            if(!fixed.matches()) return Modifier.Unresolved
            val amount=fixed.group(2).toInt()
            if(amount>15) return Modifier.Unresolved
            delta+=if(fixed.group(1)=="+") amount else -amount
            if(abs(delta)>15) return Modifier.Unresolved
        }
        return if(found) Modifier.Fixed(delta) else Modifier.None
    }
    @JvmStatic fun classify(ability:String?,setup:Boolean):Rule {
        val text=ability.orEmpty()
        if(DECEPTION.matcher(text).find()||UNKNOWN_IDENTITY.matcher(text).find()) return Rule(false,0)
        return when(val m=modifier(text)) {
            is Modifier.Fixed -> Rule(true,m.delta)
            Modifier.None -> Rule(!setup,0)
            Modifier.Unresolved -> Rule(false,0)
        }
    }
    @JvmStatic fun fixedModifier(ability:String?):Int? = (modifier(ability) as? Modifier.Fixed)?.delta

    private data class Candidate(val id:String,val rule:Rule)
    private fun options(pool:List<Candidate>,limit:Int,random:Random):List<LinkedHashMap<Int,List<String>>> {
        val dp=List(limit+1){linkedMapOf<Int,List<String>>()}
        dp[0][0]=emptyList()
        // Keep exactly the legacy shuffle order, including unsafe options. This retains
        // deterministic output under a seeded RNG and avoids changing bag distribution.
        val shuffled=ArrayList(pool)
        Collections.shuffle(shuffled,random)
        for (candidate in shuffled) {
            if(!candidate.rule.safe) continue
            for(n in limit downTo 1) for((sum,selected) in dp[n-1]) {
                val delta=sum+candidate.rule.outsiders
                if(!dp[n].containsKey(delta)) dp[n][delta]=selected+candidate.id
            }
        }
        return dp
    }
    @JvmStatic fun plan(pool:List<Option?>,base:IntArray?,adjustment:Int,existing:List<String>?,random:Random?):List<String>? {
        if(base==null||base.size!=5||random==null||base.any{it<0||it>20}) return null
        val teams=List(5){mutableListOf<Candidate>()}
        val unique=HashSet<String>()
        for(option in pool) {
            val id=option?.id ?: continue
            if(!unique.add(id)) continue
            val team=TEAMS.indexOf(option.team)
            if(team>=0) teams[team].add(Candidate(id,classify(option.ability,option.setup)))
        }
        val good=base[0]+base[1]
        val tf=options(teams[0],good,random)
        val out=options(teams[1],good,random)
        val min=options(teams[2],base[2],random)[base[2]]
        val dem=options(teams[3],base[3],random)[base[3]]
        val evil=linkedMapOf<Int,List<String>>()
        for((md,m) in min) for((dd,d) in dem) {
            val delta=md+dd
            if(!evil.containsKey(delta)||random.nextBoolean()) evil[delta]=m+d
        }
        var candidate:MutableList<String>?=null
        var found=0
        for(outsiders in 0..good) {
            val townsfolk=good-outsiders
            for((td,t) in tf[townsfolk]) for((ed,e) in evil) {
                val need=outsiders-base[1]-adjustment-td-ed
                val o=out[outsiders][need] ?: continue
                if(random.nextInt(++found)==0) candidate=(t+o+e).toMutableList()
            }
        }
        val selected=candidate ?: return null
        val travellers=linkedSetOf<String>()
        val available=linkedMapOf<String,Candidate>()
        for(option in teams[4]) if(option.rule.safe) available[option.id]=option
        existing?.forEach { id -> if(travellers.size<base[4]&&available.containsKey(id)) travellers.add(id) }
        val rest=ArrayList(available.keys)
        Collections.shuffle(rest,random)
        for(id in rest) if(travellers.size<base[4]) travellers.add(id)
        if(travellers.size!=base[4])return null
        selected.addAll(travellers)
        return selected
    }
}

