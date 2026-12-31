package com.pocketgrimoire.v2.nativeapp

import java.text.Normalizer
import java.util.Locale
import java.util.Random
import kotlin.math.abs

/** Interpreter for explicit setup clauses rather than a list of character IDs.
 *
 * The rule grammar deliberately recognizes only bounded, auditable statements.
 * Unknown conditions remain Storyteller decisions. Setup descriptions are not
 * executable instructions; ordinary character abilities may still require
 * judgment, placement, or disguises. Never equate a matching count with a
 * complete ruling on an ability. */
object SetupPolicy {
    data class Role(val id:String,val name:String,val team:String,val ability:String,val setup:Boolean)
    data class Rule(
        val deltas:Set<Int> = setOf(0),
        val absoluteOutsiders:Boolean = false,
        val absoluteValues:Set<Int>? = null,
        val minions:Int = 0,
        val demons:Int = 0,
        val noDemon:Boolean = false,
        val noEvil:Boolean = false,
        val required:Set<String> = emptySet(),
        val manual:List<String> = emptyList()
    ) {
        val autoSafe get()=manual.isEmpty()&&!absoluteOutsiders&&minions==0&&demons==0&&!noDemon&&!noEvil
    }
    private val bracket=Regex("""\[([^\]]+)]""")
    private val outsiderChoices=Regex("""^([+-]?\s*\d{1,2}|[+-]?\s*\d{1,2}\s+(?:or|to)\s+[+-]?\s*\d{1,2})\s+outsiders?\.?$""")
    private val amount=Regex("""^([+-])\s*(\d{1,2})\s+(minions?|demons?)\.?$""")
    private val required=Regex("""^\+\s*the\s+(.+?)\.?$""")
    private val villageCopies=Regex("""^\+\s*0\s+to\s+\+\s*\d+\s+(.+?)\.\s*1 of the extras is drunk\.?$""")
    private val evilAlignment=Regex("""^\d+\s+(townsfolk|outsiders?|minions?|demons?)\s+(is|are)\s+(good|evil)\.?$""")
    private val deception=Regex("""(?i)\b(?:you (?:do not know|don't know|think) you are|you are unaware you are)\b""")
    private fun normal(text:String)=text.lowercase(Locale.ROOT).replace('’','\'').trim().replace(Regex("""\s+""")," ")
    private fun key(text:String)=Normalizer.normalize(normal(text),Normalizer.Form.NFKC).filter{it.isLetterOrDigit()}
    @JvmStatic fun pairKey(a:String,b:String)=if(a<b)"$a|$b" else "$b|$a"
    private fun range(a:Int,b:Int)=if(a<=b)(a..b).toSet()else(b..a).toSet()
    private fun combine(a:Set<Int>,b:Set<Int>)=a.flatMap{x->b.map{x+it}}.filter{it in -30..30}.toSet()

    @JvmStatic fun parse(role:Role):Rule {
        val clauses=bracket.findAll(role.ability).map{normal(it.groupValues[1])}.toList()
        var deltas=setOf(0);var absolute=false;var absoluteValues:Set<Int>?=null;var minions=0;var demons=0;var noDemon=false;var noEvil=false
        val requirements=linkedSetOf<String>()
        val manual=linkedSetOf<String>()
        if(deception.containsMatchIn(role.ability))manual += "Assign the character and any shown role manually."
        for(clause in clauses) {
            // A compound setup may combine independent explicit clauses.
            // Free-text trailing sentences are retained as manual requirements.
            val options=outsiderChoices.matchEntire(clause)
            val change=amount.matchEntire(clause)
            val dependency=required.matchEntire(clause)
            val copies=villageCopies.matchEntire(clause)
            when {
                options!=null -> {
                    val components=options.groupValues[1].split(Regex("""\s+(?:or|to)\s+"""))
                    val tokens=components.mapNotNull{it.replace(" ","").toIntOrNull()}
                    if(tokens.isEmpty()||tokens.any{abs(it)>15})manual += "Unresolved outsider modification: $clause"
                    else {
                        val values=if(" to " in clause&&tokens.size==2)range(tokens.first(),tokens.last()) else tokens.toSet()
                        if(components.any{it.trim().firstOrNull() !in listOf('+','-')}) {
                            // Absolute numeric clauses are not additive.
                            if(components.all{it.trim().firstOrNull() !in listOf('+','-')}) {
                                absolute=true;absoluteValues=values;manual += "Check the specified starting Outsider count."
                            } else manual += "Review the ambiguous Outsider modification: $clause"
                        } else deltas=combine(deltas,values)
                    }
                }
                clause.matches(Regex("""^[x]\s+outsiders?\.?$""")) -> {
                    absolute=true;manual += "Choose the number of Outsiders and corresponding setup value."
                }
                clause.contains("-? to +? outsiders") -> {
                    deltas=combine(deltas,(-15..15).toSet());manual += "Choose the permitted Outsider adjustment."
                    // Some complex demons specify a minion adjustment in the same bracket.
                    Regex("""(?:^|\.\s*)([+-])\s*(\d{1,2})\s+minions?(?:\.|$)""").find(clause)?.let{
                        val m=it.groupValues[2].toIntOrNull()?:0;if(m<=15)minions+=if(it.groupValues[1]=="+")m else -m
                    }
                    if(clause.contains("evil characters are in a line"))manual += "Check the required evil seating order."
                    if(clause.contains("you choose which players are which minions"))manual += "Assign Minions according to the ability."
                }
                change!=null -> {
                    val n=change.groupValues[2].toInt()*(if(change.groupValues[1]=="+")1 else -1)
                    if(abs(n)>15)manual += "Unresolved team modification: $clause"
                    else if(change.groupValues[3].startsWith("minion"))minions+=n else demons+=n
                    // A Demon that is babysat by Minions is not a separate starting player.
                    val ability=normal(role.ability)
                    if(role.team=="demon"&&minions>0&&ability.contains("babysits")&&ability.contains("is the demon"))noDemon=true
                    manual += "Review the modified starting teams."
                }
                clause=="no evil characters" -> {noEvil=true;manual += "No evil starting characters; choose the good-team composition."}
                clause=="no demon" -> {noDemon=true;manual += "No starting Demon; resolve the ability during the game."}
                dependency!=null -> requirements += key(dependency.groupValues[1])
                copies!=null&&key(copies.groupValues[1])==key(role.name+"s") -> {
                    // The zero-extra case is always valid. Extras require the Storyteller's drunk assignment.
                }
                evilAlignment.matches(clause) -> manual += "Assign the required starting alignment; character type counts do not change."
                else -> manual += "Review this setup condition: $clause"
            }
        }
        if(clauses.isEmpty()&&role.setup){
            if(normal(role.ability).matches(Regex("""there might be (?:1|one) extra or (?:1|one) fewer outsiders? in play\.?"""))) deltas=combine(deltas,setOf(-1,0,1))
            else manual += "Review the character's setup ability."
        }
        if(deltas.isEmpty()){deltas=setOf(0);manual += "Setup adjustments exceed supported bounds."}
        return Rule(deltas,absolute,absoluteValues,minions,demons,noDemon,noEvil,requirements,manual.toList())
    }

    /** Resolve the nearest permissible roster counts, not a fabricated exact
     * count when the ability leaves the number of Outsiders to the ST. */
    @JvmStatic fun target(base:IntArray,adjust:Int,roles:List<Role>,actual:IntArray):IntArray {
        val result=base.copyOf()
        val rules=roles.map(::parse)
        val minions=rules.sumOf{it.minions};val demons=rules.sumOf{it.demons}
        val evilBefore=result[2]+result[3]
        if(rules.any{it.noEvil}){result[2]=0;result[3]=0}
        else {
            result[2]=(result[2]+minions).coerceIn(0,base.sum()-base[4])
            result[3]=if(rules.any{it.noDemon})0 else (result[3]+demons).coerceIn(0,base.sum()-base[4]-result[2])
        }
        val good=(base[0]+base[1]+evilBefore-result[2]-result[3]).coerceAtLeast(0)
        val possible=rules.fold(setOf(0)){a,r->combine(a,r.deltas)}
        val absolute=rules.any{it.absoluteOutsiders}
        val absoluteCounts=rules.mapNotNull{it.absoluteValues}.reduceOrNull{a,b->a.intersect(b)}
        val allowed=if(absolute)absoluteCounts?.takeIf{it.isNotEmpty()}?:(0..good).toSet() else possible.mapTo(linkedSetOf()){base[1]+adjust+it}
        val feasible=allowed.filter{it in 0..good}
        val chosen=(feasible.ifEmpty{allowed.toList()}).minWithOrNull(compareBy<Int>{abs(it-actual[1])}.thenBy{abs(it-(base[1]+adjust))}.thenBy{it})?:base[1]+adjust
        result[1]=chosen.coerceIn(0,good);result[0]=good-result[1]
        return result
    }
    @JvmStatic fun review(role:Role,selected:List<Role>):List<String>{
        val rule=parse(role)
        val names=selected.flatMap{listOf(key(it.name),key(it.id))}.toSet()
        return rule.manual+(if(rule.required.any{it !in names})listOf("A required partner character is missing from the bag.")else emptyList())
    }

    private data class Candidate(val role:Role,val rule:Rule,val present:Int,val needs:Int)
    private data class State(val delta:Int,val present:Int,val needs:Int)
    private fun enumerateAll(pool:List<Candidate>,count:Int,rng:Random):List<Map<State,List<Role>>> {
        val states=List(count+1){linkedMapOf<State,List<Role>>()}
        states[0][State(0,0,0)]=emptyList()
        val shuffled=ArrayList(pool).also{java.util.Collections.shuffle(it,rng)}
        for(c in shuffled) {
            for(n in count downTo 1) for((s,r) in states[n-1]) for(delta in c.rule.deltas){
                val sum=s.delta+delta
                if(sum !in -30..30)continue
                val next=State(sum,s.present or c.present,s.needs or c.needs)
                // Changing traversal order on each sample picks different legal paths.
                if(next !in states[n])states[n][next]=r+c.role
            }
        }
        return states
    }

    private val info=Regex("""\b(?:learn|know|know[s]?|number of)\b""")
    private val protect=Regex("""\b(?:safe|protected|cannot die|can't die|doesn't die|survives?)\b""")
    private val death=Regex("""\b(?:dies?|kill[s]?|death)\b""")
    private val disrupt=Regex("""\b(?:drunk|poison(?:ed|s)?|registers?|false)\b""")
    private val social=Regex("""\b(?:nominat\w+|vot\w+|execut\w+|publicly)\b""")
    private val mutate=Regex("""\b(?:becomes?|change[s]?|swap[s]?|resurrect\w+)\b""")
    private val active=Regex("""\bchoose\b""")
    private val once=Regex("""\b(?:once per game|you start knowing|first night)\b""")
    private fun score(roles:List<Role>,previous:Set<String>,jinxes:Set<String>):Double {
        val regular=roles.filter{it.team!="traveller"}
        val good=regular.filter{it.team=="townsfolk"||it.team=="outsider"}
        val mechanisms=listOf(info,protect,death,disrupt,social,mutate)
        val profiles=good.map{normal(it.ability.substringBefore('['))}
        val coverage=mechanisms.map{m->profiles.count{m.containsMatchIn(it)}}
        val infoCount=coverage.first()
        val variety=coverage.count{it>0}*.75
        // Prefer a varied good team rather than a script-independent tier list.
        val noInfo=if(good.size>=4&&infoCount==0)2.6 else 0.0
        val dominance=coverage.maxOrNull()?.let{maxOf(0.0,it-good.size*.65)}?:0.0
        val agency=if(good.size>=4&&profiles.any{active.containsMatchIn(it)}&&profiles.any{!active.containsMatchIn(it)})1.0 else 0.0
        val timing=if(profiles.any{once.containsMatchIn(it)}&&profiles.any{!once.containsMatchIn(it)})0.65 else 0.0
        val harms=regular.count{it.team=="minion"&&disrupt.containsMatchIn(normal(it.ability))}
        val underInformed=if(harms>=2&&infoCount<2)1.4 else 0.0
        var jinxCount=0
        for(i in regular.indices)for(j in i+1 until regular.size)if(pairKey(regular[i].id,regular[j].id) in jinxes)jinxCount++
        val repeated=regular.count{it.id in previous}
        return variety+agency+timing-noInfo-dominance-underInformed-3.2*jinxCount-1.7*repeated
    }

    /** Best of bounded independently shuffled, count-valid candidates. The
     * scoring is a transparent heuristic, not a guarantee of balance. */
    @JvmStatic fun plan(pool:List<Role>,base:IntArray,adjust:Int,existing:List<String>,jinxes:Set<String>,rng:Random):List<String>? {
        if(base.size!=5||base.any{it !in 0..20}||base.sum() !in 5..20)return null
        val unique=pool.distinctBy{it.id}.filter{it.team in SetupBagPlanner.TEAMS}
        val parsed=unique.associateWith(::parse)
        val keys=unique.flatMap{r->setOf(key(r.name),key(r.id)).map{it to r.id}}.groupBy({it.first},{it.second}).mapValues{it.value.distinct()}
        val dependencies=parsed.values.flatMap{it.required}.distinct().mapNotNull{k->keys[k]?.singleOrNull()}.distinct().take(4)
        val mask=dependencies.withIndex().associate{it.value to (1 shl it.index)}
        val candidates=unique.mapNotNull{role->
            val rule=parsed.getValue(role)
            if(!rule.autoSafe)return@mapNotNull null
            var needs=0
            for(req in rule.required){val bit=keys[req]?.singleOrNull()?.let{mask[it]}?:return@mapNotNull null;needs=needs or bit}
            Candidate(role,rule,mask[role.id]?:0,needs)
        }
        val teams=SetupBagPlanner.TEAMS.map{team->candidates.filter{it.role.team==team}}
        val travellers=linkedSetOf<Role>();val tr=teams[4].map{it.role}
        for(id in existing){val role=tr.firstOrNull{it.id==id};if(role!=null&&travellers.size<base[4])travellers+=role}
        for(role in ArrayList(tr).also{java.util.Collections.shuffle(it,rng)}){if(travellers.size>=base[4])break;travellers+=role}
        if(travellers.size!=base[4])return null
        val good=base[0]+base[1]
        
        val samples=if(unique.size>70)8 else 18
        val previous=existing.toSet()
        var best:List<Role>?=null;var bestScore=Double.NEGATIVE_INFINITY
        repeat(samples){
            val tf=enumerateAll(teams[0],minOf(good,teams[0].size),rng)
            val out=enumerateAll(teams[1],minOf(good,teams[1].size),rng)
            val mn=enumerateAll(teams[2],base[2],rng)[base[2]]
            val dm=enumerateAll(teams[3],base[3],rng)[base[3]]
            for((n,os) in out.withIndex()){
                val ts=tf.getOrNull(good-n)?:continue
                for((ms,m) in mn)for((ds,d) in dm)for((tsKey,t) in ts)for((osKey,o) in os){
                    if(n!=base[1]+adjust+ms.delta+ds.delta+tsKey.delta+osKey.delta)continue
                    val present=ms.present or ds.present or tsKey.present or osKey.present
                    val needs=ms.needs or ds.needs or tsKey.needs or osKey.needs
                    if((present and needs)!=needs)continue
                    val roles=t+o+m+d+travellers
                    val value=score(roles,previous,jinxes)+rng.nextDouble()*2.1
                    if(value>bestScore){best=roles;bestScore=value}
                }
            }
        }
        return best?.map{it.id}
    }
}
