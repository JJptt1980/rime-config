// cand 共用夾 使用者夾 [sync] < 一行一串按鍵 → 每行前 5 個候選
#include <rime_api.h>
#include <stdio.h>
#include <string.h>
#include <unistd.h>
int main(int c, char** v){ RimeApi* a=rime_get_api(); RIME_STRUCT(RimeTraits,t); t.shared_data_dir=v[1]; t.user_data_dir=v[2]; t.app_name="rime.cand"; t.distribution_name="t"; t.distribution_code_name="t"; t.distribution_version="1"; t.min_log_level=2;
 a->setup(&t); a->initialize(&t); if(a->start_maintenance(True)) a->join_maintenance_thread();
 if(c>3){ a->sync_user_data(); a->join_maintenance_thread(); }
 RimeSessionId s=a->create_session(); char sc[99]=""; a->get_current_schema(s,sc,99); fprintf(stderr,"schema=%s\n",sc);
 char k[256]; while(fgets(k,256,stdin)){ k[strcspn(k,"\n")]=0; a->clear_composition(s); a->simulate_key_sequence(s,k); RIME_STRUCT(RimeContext,x); printf("%s",k); if(a->get_context(s,&x)){ for(int i=0;i<x.menu.num_candidates&&i<5;i++) printf("\t%s",x.menu.candidates[i].text); a->free_context(&x);} printf("\n"); }
 a->destroy_session(s); a->finalize(); return 0; }
