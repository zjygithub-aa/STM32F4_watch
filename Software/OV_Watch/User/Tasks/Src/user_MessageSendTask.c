/* Private includes -----------------------------------------------------------*/
//includes
#include "string.h"
#include "stdio.h"

#include "main.h"
#include "stm32f4xx_it.h"
#include "rtc.h"

#include "user_TasksInit.h"
#include "user_MessageSendTask.h"

#include "ui.h"
#include "ui_EnvPage.h"
#include "ui_HRPage.h"
#include "ui_SPO2Page.h"
#include "ui_HomePage.h"
#include "ui_DateTimeSetPage.h"

#include "HWDataAccess.h"
#include "version.h"

/* Private typedef -----------------------------------------------------------*/

/* Private define ------------------------------------------------------------*/
#define BLE_RX_MAX_LEN               24
#define BLE_DATA_PUSH_PERIOD_MS      2000

/* Private variables ---------------------------------------------------------*/
struct
{
	RTC_DateTypeDef nowdate;
	RTC_TimeTypeDef nowtime;
	int8_t humi;
	int8_t temp;
	uint8_t HR;
	uint8_t SPO2;
	uint16_t stepNum;
	uint8_t bat;
	uint8_t wrist;
	uint8_t fall;
	uint8_t fall_enable;
}BLEMessage;

struct
{
	RTC_DateTypeDef nowdate;
	RTC_TimeTypeDef nowtime;
}TimeSetMessage;

static uint8_t BLE_Subscribe_Enable = 0;
static uint8_t BLE_LastFallState = 0;
static uint32_t BLE_LastPushTick = 0;

/* Private function prototypes -----------------------------------------------*/
static void BLE_NormalizeRx(const uint8_t *src, char *dst, uint16_t dst_len)
{
	uint16_t i = 0;
	uint16_t j = 0;

	if(dst_len == 0)
	{
		return;
	}

	while(i < BLE_RX_MAX_LEN && (src[i] == ' ' || src[i] == '\t' || src[i] == '\r' || src[i] == '\n'))
	{
		i++;
	}

	while(i < BLE_RX_MAX_LEN && src[i] != '\0' && src[i] != '\r' && src[i] != '\n' && j < (dst_len - 1))
	{
		dst[j++] = (char)src[i++];
	}
	dst[j] = '\0';
}

static void BLE_FillData(void)
{
	HAL_RTC_GetTime(&hrtc, &(BLEMessage.nowtime), RTC_FORMAT_BIN);
	HAL_RTC_GetDate(&hrtc, &BLEMessage.nowdate, RTC_FORMAT_BIN);
	BLEMessage.humi = (int8_t)HWInterface.AHT21.humidity;
	BLEMessage.temp = (int8_t)HWInterface.AHT21.temperature;
	BLEMessage.HR = HWInterface.HR_meter.HrRate;
	BLEMessage.SPO2 = HWInterface.HR_meter.SPO2;
	BLEMessage.stepNum = HWInterface.IMU.Steps;
	BLEMessage.bat = HWInterface.Power.power_remain;
	BLEMessage.wrist = HWInterface.IMU.wrist_state;
	BLEMessage.fall = HWInterface.IMU.fall_alert;
	BLEMessage.fall_enable = HWInterface.IMU.fall_is_enabled;
}

static void BLE_SendDataFrame(void)
{
	BLE_FillData();
	printf("OV+DATA=20%02d%02d%02d%02d%02d%02d,BAT=%u,T=%d,H=%d,HR=%u,SPO2=%u,STEP=%u,WRIST=%u,FALL=%u,FEN=%u\r\n",
		BLEMessage.nowdate.Year,
		BLEMessage.nowdate.Month,
		BLEMessage.nowdate.Date,
		BLEMessage.nowtime.Hours,
		BLEMessage.nowtime.Minutes,
		BLEMessage.nowtime.Seconds,
		BLEMessage.bat,
		BLEMessage.temp,
		BLEMessage.humi,
		BLEMessage.HR,
		BLEMessage.SPO2,
		BLEMessage.stepNum,
		BLEMessage.wrist,
		BLEMessage.fall,
		BLEMessage.fall_enable);
}

static void BLE_SendFallFrame(void)
{
	BLE_FillData();
	printf("OV+FALL=20%02d%02d%02d%02d%02d%02d,STEP=%u\r\n",
		BLEMessage.nowdate.Year,
		BLEMessage.nowdate.Month,
		BLEMessage.nowdate.Date,
		BLEMessage.nowtime.Hours,
		BLEMessage.nowtime.Minutes,
		BLEMessage.nowtime.Seconds,
		BLEMessage.stepNum);
}

//set time // OV+ST=20230629125555
uint8_t TimeFormat_Get(uint8_t * str)
{
	TimeSetMessage.nowdate.Year = (str[8]-'0')*10 + str[9]-'0';
	TimeSetMessage.nowdate.Month = (str[10]-'0')*10 + str[11]-'0';
	TimeSetMessage.nowdate.Date = (str[12]-'0')*10 + str[13]-'0';
	TimeSetMessage.nowtime.Hours = (str[14]-'0')*10 + str[15]-'0';
	TimeSetMessage.nowtime.Minutes = (str[16]-'0')*10 + str[17]-'0';
	TimeSetMessage.nowtime.Seconds = (str[18]-'0')*10 + str[19]-'0';

	if(TimeSetMessage.nowdate.Year > 0 && TimeSetMessage.nowdate.Year < 99
		&& TimeSetMessage.nowdate.Month > 0 && TimeSetMessage.nowdate.Month <= 12
		&& TimeSetMessage.nowdate.Date > 0 && TimeSetMessage.nowdate.Date <= 31
		&& TimeSetMessage.nowtime.Hours <= 23
		&& TimeSetMessage.nowtime.Minutes <= 59
		&& TimeSetMessage.nowtime.Seconds <= 59)
	{
		RTC_SetDate(TimeSetMessage.nowdate.Year, TimeSetMessage.nowdate.Month, TimeSetMessage.nowdate.Date);
		RTC_SetTime(TimeSetMessage.nowtime.Hours, TimeSetMessage.nowtime.Minutes, TimeSetMessage.nowtime.Seconds);
		printf("TIMESETOK\r\n");
		return 0;
	}

	printf("TIMESETERR\r\n");
	return 1;
}

/**
  * @brief  send the message via BLE, use uart
  * @param  argument: Not used
  * @retval None
  */
void MessageSendTask(void *argument)
{
	char rx_cmd[32];
	while(1)
	{
		if(HardInt_uart_flag)
		{
			HardInt_uart_flag = 0;
			BLE_NormalizeRx(HardInt_receive_str, rx_cmd, sizeof(rx_cmd));
			memset(HardInt_receive_str, 0, sizeof(HardInt_receive_str));

				if(rx_cmd[0] != '\0')
				{
					uint8_t IdleBreakstr = 0;
					osMessageQueuePut(IdleBreak_MessageQueue, &IdleBreakstr, NULL, 1);
					printf("RecStr:%s\r\n", rx_cmd);

				if(!strcmp(rx_cmd, "OV"))
				{
					printf("OK\r\n");
				}
				else if(!strcmp(rx_cmd, "OV+VERSION"))
				{
					printf("VERSION=V%d.%d.%d\r\n", VERSION_MAJOR, VERSION_MINOR, VERSION_PATCH);
				}
				else if(!strcmp(rx_cmd, "OV+SEND") || !strcmp(rx_cmd, "OV+GET"))
				{
					BLE_SendDataFrame();
				}
				else if(!strcmp(rx_cmd, "OV+SUB=1"))
				{
					BLE_Subscribe_Enable = 1;
					BLE_LastPushTick = HAL_GetTick();
					printf("SUB=1\r\n");
				}
				else if(!strcmp(rx_cmd, "OV+SUB=0"))
				{
					BLE_Subscribe_Enable = 0;
					printf("SUB=0\r\n");
				}
				else if(!strcmp(rx_cmd, "OV+ACKFALL"))
				{
					HWInterface.IMU.FallClearAlert();
					BLE_LastFallState = 0;
					printf("FALL=0\r\n");
				}
				else if(!strcmp(rx_cmd, "OV+FALLEN=1"))
				{
					uint8_t Datastr = 1;
					HWInterface.IMU.FallEnable();
					osMessageQueuePut(DataSave_MessageQueue, &Datastr, 0, 1);
					printf("FALLEN=1\r\n");
				}
				else if(!strcmp(rx_cmd, "OV+FALLEN=0"))
				{
					uint8_t Datastr = 1;
					HWInterface.IMU.FallDisable();
					osMessageQueuePut(DataSave_MessageQueue, &Datastr, 0, 1);
					printf("FALLEN=0\r\n");
				}
				else if(!strncmp(rx_cmd, "OV+ST=", 6) && strlen(rx_cmd) == 20)
				{
					if(ui_APPSy_EN)
					{
						TimeFormat_Get((uint8_t *)rx_cmd);
					}
					else
					{
						printf("TIMESETDISABLED\r\n");
					}
				}
				else
				{
					printf("ERR\r\n");
				}
			}
		}

		if(BLE_Subscribe_Enable)
		{
			uint32_t now = HAL_GetTick();
			if((now - BLE_LastPushTick) >= BLE_DATA_PUSH_PERIOD_MS)
			{
				BLE_LastPushTick = now;
				BLE_SendDataFrame();
			}
		}

		if(HWInterface.IMU.fall_alert && !BLE_LastFallState)
		{
			BLE_SendFallFrame();
			BLE_LastFallState = 1;
		}
		else if(!HWInterface.IMU.fall_alert)
		{
			BLE_LastFallState = 0;
		}

		osDelay(100);
	}
}
