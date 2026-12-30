package com.pocketgrimoire.v2.nativeapp;

import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.function.*;

/** Selection adapter for the common CharacterViewer. Game actions stay in MainActivity. */
final class NativePicker {
 static final String[] VIEWS={"Icons","Single column","Two columns","Tiles"};
 static CharacterViewer viewer(MainActivity h){return new CharacterViewer(h,"picker",h.data.pickerView,false);}
 static int columns(MainActivity h){return columns(h,false);}
 static int columns(MainActivity h,boolean bareIcon){return viewer(h).columns(Math.max(h.dp(180),h.dp(h.sheetWidthEstimateDp()-28)),bareIcon);}
 static LinearLayout viewButton(MainActivity h,Runnable changed){CharacterViewer v=viewer(h);return v.controls(()->{h.data.pickerView=v.mode;h.data.save();changed.run();});}
 static void animate(MainActivity h,View view){viewer(h).animate(view);}
 static final class Tile {final LinearLayout view; final View token; final TextView name,badge;Tile(LinearLayout view,View token,TextView name,TextView badge){this.view=view;this.token=token;this.name=name;this.badge=badge;}}
 static Tile tile(MainActivity h,GrimoireData.Role role,boolean ability,Runnable action){return tile(h,role,ability,false,action);}
 static Tile tile(MainActivity h,GrimoireData.Role role,boolean ability,boolean bareIcon,Runnable action){return tile(h,viewer(h),role,ability,bareIcon,action);}
 static Tile tile(MainActivity h,CharacterViewer viewer,GrimoireData.Role role,boolean ability,boolean bareIcon,Runnable action){
  CharacterViewer.Card card=viewer.card(role,bareIcon,action,()->CharacterPanel.show(h,role),ability&&viewer.abilities);
  // Keep direct selection on the entire tile, including character artwork.
  // The separate info affordance remains available even if setup long-press is used for drag.
  if(ability&&viewer.abilities&&viewer.mode==CharacterViewer.ICONS){TextView info=h.vectorButton("info","Read "+role.name+" ability",()->CharacterPanel.show(h,role));h.add(card.view,info,-1,48,0);}
  return new Tile(card.view,card.art,card.name,card.badge);
 }
 static void rows(MainActivity h,LinearLayout parent,List<GrimoireData.Role> roles,boolean abilities,Consumer<GrimoireData.Role> action,BiConsumer<GrimoireData.Role,Tile> hook){rows(h,parent,roles,abilities,false,action,hook);}
 static void rows(MainActivity h,LinearLayout parent,List<GrimoireData.Role> roles,boolean abilities,boolean bareIcon,Consumer<GrimoireData.Role> action,BiConsumer<GrimoireData.Role,Tile> hook){
  CharacterViewer v=viewer(h);int cols=columns(h,bareIcon);for(int start=0;start<roles.size();start+=cols){LinearLayout row=h.row();row.setGravity(Gravity.TOP);for(int j=0;j<cols;j++){View child;if(start+j>=roles.size())child=new View(h);else{GrimoireData.Role role=roles.get(start+j);Tile tile=tile(h,v,role,abilities,bareIcon,()->action.accept(role));if(hook!=null)hook.accept(role,tile);child=tile.view;}LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);if(j>0)p.leftMargin=h.dp(5);row.addView(child,p);}h.add(parent,row,-1,-2,5);}
 }
}
