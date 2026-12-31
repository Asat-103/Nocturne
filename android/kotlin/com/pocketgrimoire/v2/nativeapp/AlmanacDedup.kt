package com.pocketgrimoire.v2.nativeapp

import java.util.Locale

/** Presentation-only duplicate suppression. Original verified source is never changed.
 * Remove exact equivalent facts already displayed in the native reference; retain every divergent
 * or additional source fact, including distinct jinx wording, artwork credits, and editions. */
internal object AlmanacDedup {
    private val NON_WORD=Regex("[^\\p{L}\\p{N}]")
    private fun norm(value:String?)=NON_WORD.replace((value?:"").lowercase(Locale.ROOT).replace("&","and"),"")
    private fun same(a:String?,b:String?)=norm(a)==norm(b)
    @JvmStatic @JvmOverloads fun visibleBlocks(data:GrimoireData,role:GrimoireData.Role,blocks:List<WikiClient.Block>,quickReference:Boolean=true):List<WikiClient.Block>{
        val facts=CharacterReferenceFacts.build(data,role)
        val jinxKeys=HashMap<String,MutableSet<String>>()
        for(j in facts.jinxes){
            val name=data.official[j.id]?.name?:facts.imported[j.id]?.name()?:j.id
            val reason=norm(j.reason)
            if(reason.isNotEmpty()){val keys=jinxKeys.getOrPut(j.id){HashSet()};keys.add(reason);keys.add(norm(name)+reason)}
        }
        val editionName=GrimoireData.EDITIONS[role.edition]
        val remove=BooleanArray(blocks.size)
        for(i in blocks.indices){
            val b=blocks[i]
            if(b.kind==WikiClient.Kind.TABLE&&b.cells.size==2){
                val left=b.cells[0];val right=b.cells[1]
                if(left.columnSpan==1&&left.rowSpan==1&&right.columnSpan==1&&right.rowSpan==1){
                    if(same(left.text,"Type")&&(same(right.text,facts.team)||same(right.text,role.team))&&left.media.isEmpty()&&right.media.isEmpty())remove[i]=true
                    else{
                        // A source jinx row must identify one known counterpart. Never suppress an
                        // unrelated table merely because it happens to contain the same phrase.
                        val mediaPartners=(left.media+right.media).mapNotNull{m->data.official.values.firstOrNull{same(it.name,m.characterTitle)}}.distinctBy{it.id}
                        val partner=mediaPartners.ifEmpty{
                            val firstLink=(left.runs+right.runs).firstOrNull{it.style==WikiClient.Style.LINK}
                            val first=firstLink?.let{link->data.official.values.firstOrNull{same(it.name,link.target)}}
                            listOfNotNull(first)
                        }
                        val row=norm(left.text+right.text)
                        if(quickReference&&partner.size==1&&jinxKeys[partner[0].id]?.contains(row)==true)remove[i]=true
                    }
                }
            }
            if(editionName!=null&&b.semantic==WikiClient.Semantic.MEDIA&&b.media!=null&&same(b.media.characterTitle,editionName)&&
                (b.text.isEmpty()||same(b.text,editionName))&&b.media.caption.isEmpty())remove[i]=true
        }
        // Hide an orphaned source label only if its complete following run was duplicated.
        for(i in blocks.indices){
            val b=blocks[i]
            val key=norm(b.text)
            if(key!="appearsin"&&!key.startsWith("relatedjinxes"))continue
            var j=i+1;var saw=false;var retained=false
            while(j<blocks.size){
                val next=blocks[j]
                val eligible=if(key=="appearsin")next.semantic==WikiClient.Semantic.MEDIA else next.kind==WikiClient.Kind.TABLE
                if(!eligible)break
                saw=true;if(!remove[j])retained=true;j++
            }
            if(saw&&!retained)remove[i]=true
        }
        return blocks.filterIndexed{i,_->!remove[i]}
    }
}
