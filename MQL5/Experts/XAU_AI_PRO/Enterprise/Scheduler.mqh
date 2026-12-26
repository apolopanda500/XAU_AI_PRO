//+------------------------------------------------------------------+
//|                                                    Scheduler.mqh |
//|                                  Task Scheduler System           |
//|                                            XAU_AI_PRO v1.2.9       |
//+------------------------------------------------------------------+

#ifndef SCHEDULER_MQH
#define SCHEDULER_MQH

enum TaskFrequency { TASK_ONCE, TASK_DAILY, TASK_HOURLY, TASK_CUSTOM };

typedef void (*TaskCallback)();

struct ScheduledTask
{
   string        name;
   TaskFrequency frequency;
   int           hour;
   int           minute;
   datetime      last_run;
   datetime      next_run;
   bool          enabled;
   TaskCallback   callback;
};

class CScheduler
{
private:
   static ScheduledTask m_tasks[];
   static int           m_task_count;
   static bool          m_initialized;
public:
   static void Init();
   static void AddTask(string name, TaskFrequency freq, int hour, int minute, TaskCallback callback);
   static void Run();
   static void EnableTask(string name);
   static void DisableTask(string name);
   static void RemoveTask(string name);
   static int GetTaskCount();
   static string GetStatus();
   static void LogStatus();
};

ScheduledTask CScheduler::m_tasks[];
int CScheduler::m_task_count = 0;
bool CScheduler::m_initialized = false;

void CScheduler::Init()
{
   if(m_initialized) return;
   ArrayResize(m_tasks, 20);
   m_task_count = 0;
   m_initialized = true;
   if(LogInicioDetalhe()) { Print("[SCHEDULER] Scheduler initialized"); }
}

void CScheduler::AddTask(string name, TaskFrequency freq, int hour, int minute, TaskCallback callback)
{
   if(!m_initialized) Init();
   if(m_task_count >= ArraySize(m_tasks)) return;
   
   ScheduledTask task;
   task.name = name;
   task.frequency = freq;
   task.hour = hour;
   task.minute = minute;
   task.last_run = 0;
   task.next_run = TimeCurrent();
   task.enabled = true;
   task.callback = callback;
   
   m_tasks[m_task_count++] = task;
}

void CScheduler::Run()
{
   if(!m_initialized) return;
   datetime now = TimeCurrent();
   
   for(int i = 0; i < m_task_count; i++)
   {
      if(!m_tasks[i].enabled) continue;
      if(now < m_tasks[i].next_run) continue;
      if(m_tasks[i].callback == NULL) continue;
      
      m_tasks[i].callback();
      m_tasks[i].last_run = now;
      
      // Calculate next run
      switch(m_tasks[i].frequency)
      {
         case TASK_ONCE:
            m_tasks[i].enabled = false;
            break;
         case TASK_DAILY:
            m_tasks[i].next_run = now + 86400;
            break;
         case TASK_HOURLY:
            m_tasks[i].next_run = now + 3600;
            break;
         case TASK_CUSTOM:
            {
               // Custom scheduling based on hour/minute
               datetime next = now + 60; // Next minute fallback
               m_tasks[i].next_run = next;
            }
            break;
      }
   }
}

void CScheduler::EnableTask(string name)
{
   for(int i = 0; i < m_task_count; i++)
   {
      if(m_tasks[i].name == name) { m_tasks[i].enabled = true; break; }
   }
}

void CScheduler::DisableTask(string name)
{
   for(int i = 0; i < m_task_count; i++)
   {
      if(m_tasks[i].name == name) { m_tasks[i].enabled = false; break; }
   }
}

void CScheduler::RemoveTask(string name)
{
   for(int i = 0; i < m_task_count; i++)
   {
      if(m_tasks[i].name == name)
      {
         ArrayRemove(m_tasks, i, 1);
         m_task_count--;
         break;
      }
   }
}

int CScheduler::GetTaskCount() { return m_task_count; }

string CScheduler::GetStatus()
{
   // v1.2.292 (09/12/2026) - P1.3786: a linha saia como "Tasks: 0 | " - um
   // separador sem nada depois, e a palavra "Tasks" nao dizia de quem eram as
   // tarefas nem o que era contado. MEDIDO no journal de 09/12/2026 (builds
   // v1.2.290 e v1.2.291, 08:31 e 08:36, conta demo 1302510369): a linha saiu
   // nos dois graficos, sempre com zero tarefas e sempre com o separador orfao.
   // Passa a nomear o ESCOPO (tarefas registadas nesta instancia) e o separador
   // so aparece quando ha tarefas para listar.
   string s = StringFormat("tarefas_registadas(nesta_instancia)=%d", m_task_count);
   string lista = "";
   for(int i = 0; i < m_task_count; i++)
      lista += (StringLen(lista) > 0 ? " " : "") +
               StringFormat("%s(%s)", m_tasks[i].name, m_tasks[i].enabled ? "ON" : "OFF");
   if(StringLen(lista) > 0) s += " | lista=" + lista;
   else                     s += " | lista=vazia";
   return s;
}

void CScheduler::LogStatus() { if(AccountLogGatePodeImprimir("scheduler", 3600)) { Print("[SCHEDULER] " + GetStatus()); } }

#endif // SCHEDULER_MQH
