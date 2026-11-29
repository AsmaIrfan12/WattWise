# How WattWise data is produced

This document explains where every energy reading in WattWise comes from: the 50
synthetic (demo) homes, and the one real home that sends data from a Raspberry Pi. It
names the code responsible, gives the exact rules and numbers the code uses, and lists
the properties of the resulting data that matter when analysing it.

Everything here was read from the code in this repository and checked against the live
server. Figures marked "observed" were measured on the server on **29 November 2026,
00:25 UTC**.

## Contents

1. [The two sources at a glance](#1-the-two-sources-at-a-glance)
2. [Where the code is](#2-where-the-code-is)
3. [Synthetic homes](#3-synthetic-homes)
4. [The real home](#4-the-real-home)
5. [From readings to kWh, cost and daily totals](#5-from-readings-to-kwh-cost-and-daily-totals)
6. [Other generated data](#6-other-generated-data)
7. [Limitations to state in any analysis](#7-limitations-to-state-in-any-analysis)
8. [How to check this yourself](#8-how-to-check-this-yourself)

---

## 1. The two sources at a glance

| | Synthetic homes | Real home |
|---|---|---|
| Homes | 50 (home ids 1 to 50) | 1 (home id 51, "Asma's Home") |
| Devices sending data | 159 | 6 |
| Produced by | `dummy_data_sender.py`, a container on the server | Tapo P110 smart plugs, Home Assistant and `rpi_mqtt_publisher.py` on a Raspberry Pi |
| What a value is | A random draw from a rule-based model | A measurement by a smart plug |
| Reaches the server by | HTTP, `POST /api/readings/` | MQTT, topic `wattwise/homes/home_001/devices/<device>/data` |
| Interval | about 302 s (5 minutes) | about 30 s |
| Stored in | MySQL only | MySQL and InfluxDB |
| First reading | 1 Oct 2026, 15:36 UTC | 12 Oct 2026, 12:20 UTC |
| Readings stored (observed) | 2,530,051 | 816,712 |
| Readings per device per day (observed) | 273 | 2,856 |
| Mean energy per home per day (observed, last 14 days) | 18.3 kWh | 0.88 kWh |
| Account flag | `users.is_synthetic = 1` | `users.is_synthetic = 0` |

Both kinds of reading land in the same table (`energy_readings`) and go through the
same aggregation, alert, ranking and persona code. The only way to tell them apart
afterwards is the `is_synthetic` flag on the account that owns the home.

---

## 2. Where the code is

All paths are relative to the repository root. On the server the repository is at
`/opt/wattwise`.

### Synthetic data

| File | What it does | Where it runs |
|---|---|---|
| `dummy_data_sender.py` | **The generator.** Holds the appliance model, the 15 household profiles and the loop that sends one reading per device every 5 minutes. | Container `wattwise-dummy-sender` on the server |
| `Dockerfile.dummy` | Builds the generator's container image. | Server, at build time |
| `docker-compose.yml`, service `dummy-data-sender` | Starts the generator with `--no-backfill --interval 300`. | Server |
| `Server Side/backend/participants.csv` | The 50 synthetic accounts: name, email, password, address, occupants, home type. The generator signs in with these. | Copied into the generator's image and the backend's image |
| `Server Side/backend/seed_participants.py` | Creates the 50 accounts, their homes and their devices in the database the first time the stack starts. Also creates the real participant's account and fixed devices. | Container `db-seed`, once per `docker compose up` |
| `create_cardiff_50_participants.ps1` | The script that originally wrote the participants file. Contains the hand-typed list of 50 names. | A developer's PC (not on the server at run time) |
| `Server Side/backend/app/routers/readings.py` | `POST /api/readings/`: receives each synthetic reading and stores it. | Backend container |
| `Server Side/backend/app/migrations.py`, step 3 | Marks every account whose email ends in `@wattwise-cardiff.co.uk` as synthetic. | Backend, at start-up |

### Real data

| File | What it does | Where it runs |
|---|---|---|
| `Sensing Layer/rpi_mqtt_publisher.py` | **The publisher.** Reads the latest power value of each plug from Home Assistant's database every 30 s and publishes it over MQTT. | The Raspberry Pi in the home |
| `Sensing Layer/deployments/asma-irfan/rpi_publisher_config.yaml` | The real home's configuration: its six devices and how each maps to a Home Assistant sensor. | The Raspberry Pi |
| `Sensing Layer/hass-addon/wattwise-publisher/` | The same publisher packaged as a Home Assistant add-on. | The Raspberry Pi |
| `Server Side/mosquitto/config/mosquitto.conf` | The MQTT broker the Pi connects to. | Container `wattwise-mosquitto` |
| `Server Side/backend/app/mqtt_client.py` | Receives each MQTT message, checks it, and writes it to MySQL and InfluxDB. | Container `wattwise-worker` |

### Shared by both

| File | What it does |
|---|---|
| `Server Side/backend/app/energy_analysis.py` | Turns a series of power readings into kWh, cycles and active minutes (`detect_usage_cycles`). |
| `Server Side/backend/app/scheduler.py` | The scheduled jobs: hourly and daily aggregation, alerts, rankings. |
| `Server Side/backend/app/models.py` | The tables: `energy_readings`, `hourly_summary`, `daily_summary`, `home_daily_totals`. |
| `Server Side/backend/app/config.py` | Tariffs and thresholds. |

### Present but not used to feed the server

| File | What it is |
|---|---|
| `Server Side/backend/app/synthetic_data.py` and `Server Side/scripts/generate_cardiff_synthetic_data.py` | A second, simpler generator that can export a CSV or post readings. Unlike the running generator its random numbers are seeded, so its output can be reproduced. It is not started by `docker-compose.yml` and has not produced the data on the server. |
| `Server Side/backend/app/routers/admin.py`, `POST /api/admin/decisions/simulate` | The "Decision Impact Simulator" (see section 6). |

---

## 3. Synthetic homes

### 3.1 How the accounts, homes and devices were created

1. **Names.** `create_cardiff_50_participants.ps1` contains a hand-typed list of 50
   names. No name-generating library (such as Faker) is used anywhere in the project.
2. **Emails.** Built from the name and a running number:
   `firstname.lastname.N@wattwise-cardiff.co.uk`.
3. **Home details.** Assigned by position in the list, not at random: occupants cycle
   2, 3, 4, 5, 6; the address and home type rotate through ten Cardiff areas. Result:
   20 terraced, 15 semi-detached, 10 flats, 5 detached; ten homes for each household
   size from 2 to 6.
4. **The participants file.** The script's output was saved as
   `Server Side/backend/participants.csv`, which is the file the system uses. Its
   `UserID`, `HomeID` and `Status` columns describe that first run on an earlier server
   and are **not** used now. (`wattwise_cardiff_participants_20260403-105251.csv` in
   the repository root is the original export: the same 50 accounts plus one extra row.
   It is kept for reference; nothing on the server reads it.)
5. **Database rows.** When the stack starts, `seed_participants.py` creates one user
   and one home per row. For each synthetic home it then creates devices: the number is
   the file's `Devices` column, raised to three if lower, and the appliance types are
   picked **at random** from six (`random.sample`). Each device gets an identifier of
   the form `sensor.<appliance>_<6 random hex digits>`.
6. **The flag.** A database migration sets `is_synthetic = 1` on every account with a
   `@wattwise-cardiff.co.uk` email.

Observed result: 50 homes, 159 devices. 45 homes have 3 devices, 2 have 4, 2 have 5 and
1 has 6.

| Appliance | Synthetic devices |
|---|---|
| Dishwasher | 33 |
| Toaster | 30 |
| Washing machine | 28 |
| Air fryer | 23 |
| Microwave | 23 |
| Kettle | 22 |

The occupants and home type stored on each home are **not** read by the generator. They
only matter later: the ranking divides a home's energy by its number of occupants.

### 3.2 How the generator runs

The server starts it with:

```
python dummy_data_sender.py --url http://wattwise-backend:8000 --no-backfill --interval 300 --csv participants.csv
```

On start it signs in as each of the 50 accounts, reads that account's home and device
list from the API, and assigns the home a household profile:

```
profile = HOUSEHOLD_PROFILES[row_index % 15]
```

where `row_index` is the account's position in the participants file. So the profile
depends only on the order of the file: home 1 gets profile 1, home 16 gets profile 1
again, and so on. Profiles 1 to 5 have four homes each; profiles 6 to 15 have three.

Then, forever:

1. For every device of every home, generate one reading (section 3.5).
2. Send each reading with `POST /api/readings/`, eight in parallel. No timestamp is
   sent, so the server stamps the reading with its own clock (UTC) on arrival.
3. Sleep 300 seconds.

Observed: the container has run without a restart since 1 Oct 2026, 15:35 UTC. Each
cycle sends 159 readings and takes about 2 seconds, so cycles are about 302 seconds
apart.

The device list is read once, at start. A device added to a synthetic home later gets
no readings until the generator is restarted.

### 3.3 The appliance model

`APPLIANCE_BASE` in `dummy_data_sender.py`:

| Appliance | "On" power (W) | Standby power (W) | Typical hours (UTC) | Chance per slot in a typical hour | Chance per slot otherwise |
|---|---|---|---|---|---|
| Kettle | 1800 to 2500 | 0 to 1 | 6, 7, 8, 9, 10, 12, 15, 16, 20, 21 | 0.30 | 0.06 |
| Microwave | 600 to 950 | 2 to 4 | 7, 12, 13, 17, 18, 19, 20 | 0.18 | 0.03 |
| Washing machine | 300 to 2100 | 0 to 2 | 8, 9, 10, 11, 13, 14, 19 | 0.15 | 0.06 |
| Dishwasher | 700 to 1900 | 1 to 3 | 13, 14, 20, 21, 22 | 0.18 | 0.03 |
| Toaster | 700 to 900 | 0 to 1 | 7, 8, 9, 12, 13 | 0.22 | 0.02 |
| Air fryer | 900 to 1600 | 0 to 1 | 12, 13, 17, 18, 19, 20 | 0.14 | 0.02 |

Voltage is drawn from 228 to 234 V. A device of any other type gets a constant trickle
of 1 to 5 W.

### 3.4 The household profiles

`HOUSEHOLD_PROFILES` in `dummy_data_sender.py`. "Observed kWh/day" is the mean daily
total of the homes with that profile over the last 14 complete days.

| # | Profile | Scale | Awake (UTC) | Home on weekdays 9 to 17 | Peak avoidance | Weekend boost | Noise | Spike chance | Homes | Observed kWh/day |
|---|---|---|---|---|---|---|---|---|---|---|
| 1 | Eco Champion | 0.52 | 06 to 21 | yes | 0.90 | 1.05 | 0.08 | 0.008 | 1, 16, 31, 46 | 2.6 |
| 2 | Single Working Professional | 0.72 | 07 to 23 | no | 0.15 | 1.60 | 0.18 | 0.008 | 2, 17, 32, 47 | 6.3 |
| 3 | Family with Young Children | 1.45 | 06 to 22 | no | 0.20 | 1.30 | 0.25 | 0.015 | 3, 18, 33, 48 | 46.4 |
| 4 | Retired High Consumer | 1.30 | 07 to 21 | yes | 0.10 | 1.10 | 0.10 | 0.008 | 4, 19, 34, 49 | 32.6 |
| 5 | Night-Owl Student | 0.68 | 11 to 03 | yes | 0.05 | 1.20 | 0.35 | 0.020 | 5, 20, 35, 50 | 6.8 |
| 6 | Active Improver | 0.92 | 06 to 23 | no | 0.65 | 1.25 | 0.14 | 0.008 | 6, 21, 36 | 5.7 |
| 7 | Tech-Savvy Eco | 0.45 | 07 to 23 | no | 0.85 | 1.15 | 0.07 | 0.008 | 7, 22, 37 | 0.9 |
| 8 | Disengaged High Consumer | 1.65 | 08 to 00 | yes | 0.00 | 1.35 | 0.30 | 0.025 | 8, 23, 38 | 60.4 |
| 9 | Work-From-Home | 1.05 | 07 to 22 | yes | 0.30 | 1.10 | 0.16 | 0.008 | 9, 24, 39 | 15.0 |
| 10 | Weekend Heavy | 0.88 | 08 to 23 | no | 0.25 | 2.20 | 0.22 | 0.008 | 10, 25, 40 | 10.8 |
| 11 | Large Busy Family | 1.80 | 05 to 23 | no | 0.10 | 1.40 | 0.28 | 0.020 | 11, 26, 41 | 73.4 |
| 12 | Energy-Anxious Moderate | 0.80 | 07 to 22 | yes | 0.55 | 1.15 | 0.40 | 0.008 | 12, 27, 42 | 4.1 |
| 13 | Early Bird Couple | 0.90 | 05 to 20 | no | 0.70 | 1.20 | 0.12 | 0.008 | 13, 28, 43 | 2.9 |
| 14 | Shift Worker | 0.78 | 13 to 01 | no | 0.05 | 1.30 | 0.20 | 0.008 | 14, 29, 44 | 4.4 |
| 15 | Frugal Elderly Single | 0.38 | 07 to 20 | yes | 0.80 | 1.05 | 0.06 | 0.008 | 15, 30, 45 | 1.0 |

Each profile also has an **affinity** for each appliance, a multiplier applied on top of
its scale:

| # | Profile | Kettle | Microwave | Washing machine | Dishwasher | Toaster | Air fryer |
|---|---|---|---|---|---|---|---|
| 1 | Eco Champion | 1.1 | 0.6 | 0.7 | 0.5 | 1.0 | 0.4 |
| 2 | Single Working Professional | 1.3 | 1.8 | 0.5 | 0.4 | 0.9 | 1.4 |
| 3 | Family with Young Children | 1.4 | 1.3 | 2.8 | 1.9 | 1.6 | 1.2 |
| 4 | Retired High Consumer | 1.8 | 0.9 | 1.2 | 1.0 | 1.3 | 0.7 |
| 5 | Night-Owl Student | 1.6 | 2.0 | 0.4 | 0.2 | 0.5 | 1.5 |
| 6 | Active Improver | 1.0 | 1.1 | 1.2 | 1.1 | 1.0 | 1.0 |
| 7 | Tech-Savvy Eco | 0.7 | 0.8 | 0.6 | 0.7 | 0.5 | 0.6 |
| 8 | Disengaged High Consumer | 1.5 | 1.4 | 1.6 | 1.8 | 1.3 | 1.7 |
| 9 | Work-From-Home | 2.0 | 1.4 | 1.1 | 0.9 | 1.2 | 1.1 |
| 10 | Weekend Heavy | 1.0 | 1.0 | 1.5 | 1.3 | 1.0 | 1.3 |
| 11 | Large Busy Family | 1.7 | 1.6 | 3.5 | 2.5 | 2.0 | 1.8 |
| 12 | Energy-Anxious Moderate | 1.1 | 0.9 | 0.8 | 0.6 | 1.0 | 0.7 |
| 13 | Early Bird Couple | 1.5 | 0.7 | 1.3 | 0.9 | 1.4 | 0.8 |
| 14 | Shift Worker | 1.2 | 1.6 | 0.9 | 0.7 | 0.6 | 1.5 |
| 15 | Frugal Elderly Single | 1.4 | 0.5 | 0.4 | 0.2 | 0.9 | 0.3 |

These profile names describe how the data was generated. They are **not** the personas
the system assigns. The system's personas (Eco Champion, Active Improver, Steady User,
High Consumer, Disengaged) come from clustering in `persona_classifier.py` and are
computed from the data, without knowing which profile produced it.

### 3.5 How one reading is generated

Function `generate_reading(appliance, time, profile, interval)`. The time is the
current UTC time. Python's `random` module is used and it is **not seeded**, so a run
cannot be reproduced exactly.

Let

```
scale = profile.scale × profile.affinity[appliance]          (× weekend_boost on Saturday and Sunday)
```

**Step 1. Occupancy.**

The first rule that applies is used:

| Situation | Occupancy |
|---|---|
| A weekday between 09:00 and 17:00, for a household that is out on weekdays | 0.05 |
| The household is asleep (outside its awake hours) | 0 |
| Otherwise | 1 |

**Step 2. Peak avoidance.** If the hour is 16, 17 or 18, then with probability
`peak_avoidance` the reading is forced to standby power and the function returns here.

**Step 3. On or off.**

```
p = chance for a typical hour, if this hour is typical for the appliance, else the base chance
p_on = min(0.95, p × scale × occupancy)
```

The appliance is "on" with probability `p_on`.

**Step 4. Power.**

- On: `watts = U(on range) × scale + Normal(0, noise × that value)`, never below 10 W.
- Off: `watts = U(standby range)`.

**Step 5. Spike.** Independently of everything above, with probability `spike chance`
the power is replaced by `U(on range) × scale × U(1.8, 3.0)`. This step also applies
while the household is asleep or out.

**Step 6. Energy.**

```
energy_kwh = watts / 1000 × interval / 60        with interval = 5 minutes
```

The reading sent is `power_watts`, `current_amps`, `voltage_volts`, `energy_kwh` and
`switch_state`. The server refuses any reading above 50,000 W.

Two consequences of this design:

- **`scale` is used twice.** It raises the chance of being on and it multiplies the
  wattage. A high-scale home does not only use an appliance more often; its appliance
  also draws more power than the appliance could.
- **Every reading is an independent draw.** There is no memory from one 5-minute slot
  to the next, so the data contains no appliance cycles (a 90-minute wash, a 3-minute
  boil), only isolated slots.

### 3.6 Worked examples

**Home 1, Eco Champion, kettle, a Tuesday at 08:00 UTC.**

- scale = 0.52 × 1.1 = 0.572
- Awake, someone home: occupancy 1. Hour 8 is a typical kettle hour: p = 0.30.
- p_on = 0.30 × 0.572 = 0.172, so about one slot in six is "on". (Running the function
  200,000 times for this case gave 0.180: the 0.172 plus the 0.008 spike chance.)
- When on: power = U(1800, 2500) × 0.572, between 1,030 and 1,430 W (mean 1,230 W),
  plus noise with a standard deviation of 8%.
- At 1,230 W the reading carries energy_kwh = 1.23 × 5 / 60 = 0.1025 kWh.
- A spike (chance 0.008 per slot) would be between 1,853 and 4,290 W.

**Home 11, Large Busy Family, washing machine, a Saturday at 10:00 UTC.**

- scale = 1.80 × 3.5 × 1.40 (weekend) = 8.82
- p_on = min(0.95, 0.15 × 8.82) = 0.95, so the machine is on in almost every slot.
- When on: power = U(300, 2100) × 8.82, between 2,650 and 18,500 W before noise. A
  spike can reach 55,000 W; anything above 50,000 W is refused by the server.
- A real washing machine on a UK 13 A socket cannot draw more than about 3,000 W.

### 3.7 What the generator actually produced (observed, last 7 days)

| Appliance | Readings | Slots "on" (10 W or more) | Mean power when on | Highest reading |
|---|---|---|---|---|
| Kettle | 42,019 | 16.2% | 4,846 W | 28,157 W |
| Washing machine | 53,476 | 7.0% | 3,368 W | 26,242 W |
| Dishwasher | 63,032 | 6.5% | 4,487 W | 32,030 W |
| Toaster | 57,302 | 6.2% | 2,123 W | 12,516 W |
| Microwave | 43,927 | 7.7% | 1,668 W | 10,763 W |
| Air fryer | 43,916 | 5.0% | 2,874 W | 18,259 W |

- 3.5% of all synthetic readings, and 45% of the "on" readings, are above 3,000 W.
- Daily energy per synthetic home over the last 14 days: mean 18.3 kWh, lowest 0.25,
  highest 192.6.

### 3.8 The daily gap

The synthetic data has a hole of about 65 minutes roughly once a day, in all 159
devices at the same moment.

- **Cause.** The generator signs in again every 300 cycles, which is about 25 hours and
  10 minutes. The server's sign-in tokens last 24 hours. For the time in between, every
  reading is refused.
- **Size.** 13 or 14 consecutive cycles are lost in every 300, about 4.6% of the data.
  That is why a device has 273 readings a day and not 286.
- **Drift.** The gap starts about 70 minutes later each day. Observed starts: 24 Nov
  03:52, 25 Nov 05:02, 26 Nov 06:12, 27 Nov 07:22, 28 Nov 08:32 (UTC).
- **Effect.** The hour or two covering the gap have little or no energy for every
  synthetic home. As the gap moves through the day it eventually sits on the morning
  and evening hours as well.

---

## 4. The real home

### 4.1 The chain

```
Tapo P110 smart plug  (measures power)
   → Home Assistant on the Raspberry Pi  (records each value in its own InfluxDB, database "homeassistant", measurement "W")
      → rpi_mqtt_publisher.py on the Pi  (every 30 s: read the latest value, publish it)
         → MQTT broker on the server  (Mosquitto, account "home_001")
            → mqtt_client.py in the worker container  (check, then store)
               → MySQL table energy_readings   and   InfluxDB measurement "W"
```

### 4.2 The six devices

From `Sensing Layer/deployments/asma-irfan/rpi_publisher_config.yaml` and
`seed_participants.py` (`FIXED_DEVICES`). Unlike the synthetic homes, these identifiers
are fixed, because the Pi and the server must agree on them.

| Device | Server identifier (`entity_id`) | Home Assistant sensor read on the Pi |
|---|---|---|
| Air fryer | `sensor.airfryer_04d1f4` | `airfryer_current_consumption` |
| Dishwasher | `sensor.dishwasher_aebe90` | `dishwasher_current_consumption` |
| Microwave | `sensor.microwave_821ec2` | `microwave_current_consumption` |
| Washing machine | `sensor.washing_machine_b612c5` | `washing_machine_current_consumption` |
| Kettle | `sensor.kettle_3f8a1c` | `kettle_current_consumption` |
| Toaster | `sensor.toaster_9c2e7b` | `toaster_current_consumption` |

The home is registered with 1 occupant and home type "flat".

The file in the repository shows the broker address used when the server had a domain
name. The Pi was later pointed at the current server by editing its own copy, which is
not in the repository.

### 4.3 What the publisher does every 30 seconds

For each device (`_build_payload` in `rpi_mqtt_publisher.py`):

1. Ask the Pi's InfluxDB for the **most recent** value of the device's power sensor:
   `SELECT value FROM "W" WHERE entity_id = '<sensor>' ORDER BY time DESC LIMIT 1`.
2. Reject it if it is not a number, is negative, or is above 50,000.
3. Build the message:

| Field | Value |
|---|---|
| `power_watts` | The value read, in watts |
| `energy_kwh` | `power_watts / 1000 × 30 / 3600`, an estimate for the 30 s interval |
| `voltage_volts` | Always 230.0 (assumed, not measured) |
| `current_amps` | Measured if a current sensor is configured, otherwise `power_watts / 230` |
| `switch_state` | The plug's switch state if configured |
| `timestamp` | The Pi's clock at the moment of sending, UTC |
| `source_timestamp`, `age_seconds` | When Home Assistant recorded the value, and how old it is (publisher 1.1.0 only) |
| `entity_id`, `home_id`, `appliance_key`, `device_name` | Identity |

4. Publish it to `wattwise/homes/home_001/devices/<device>/data` with delivery
   confirmation (QoS 1).

Points that matter for analysis:

- **It is a sample, not an average.** Each message is the latest value Home Assistant
  holds. If the plug reported three values in 30 seconds, two are not sent. If it
  reported none, the previous value is sent again.
- **Repeated values.** A plug that goes offline while drawing power would have its last
  value repeated indefinitely. Publisher 1.1.0 stops sending a value above 5 W that has
  not changed for 15 minutes (`stale_after_seconds: 900`). Whether the Pi runs 1.1.0 or
  the earlier 1.0 could not be checked from the server.

### 4.4 What the server does with each message

`mqtt_client.py`:

1. Reads the home from the topic (`home_001`) and finds the home registered for that
   broker account. A message for an unknown home is rejected.
2. Finds the device by `(home, entity_id)`. A message for an unknown device is
   rejected, so one home cannot write into another home's device.
3. Checks the numbers: power between 0 and 50,000 W, energy between 0 and 100 kWh.
4. Takes the reading's time from `timestamp`. A time more than 5 minutes in the future
   is replaced by the server's time; a time more than 30 days old is rejected.
5. Skips an exact duplicate (same device and time).
6. Writes the reading to MySQL `energy_readings` and to InfluxDB measurement `W`
   (tags `entity_id`, `home_id`).
7. Updates the device's and the home's "last seen" time.

### 4.5 What the real home actually produced (observed, last 7 days)

| Appliance | Readings | Per day | Slots "on" (10 W or more) | Mean power when on | Highest reading |
|---|---|---|---|---|---|
| Air fryer | 20,004 | 2,858 | 0.62% | 1,002 W | 1,621 W |
| Dishwasher | 20,006 | 2,858 | 1.13% | 535 W | 1,988 W |
| Kettle | 19,972 | 2,853 | 0.47% | 2,812 W | 2,868 W |
| Microwave | 20,002 | 2,857 | 2.83% | 177 W | 1,797 W |
| Toaster | 19,971 | 2,853 | 0.16% | 1,326 W | 1,394 W |
| Washing machine | 19,983 | 2,855 | 2.14% | 536 W | 2,237 W |

- 2,856 readings per device per day, against 2,880 if every 30 s slot arrived (99.2%).
- Daily energy for the home over the last 14 days: mean 0.88 kWh, lowest 0.05, highest
  2.06.

---

## 5. From readings to kWh, cost and daily totals

The same code processes both sources.

### 5.1 Hourly energy

Every 30 minutes `aggregate_hourly` (in `scheduler.py`) takes each device's readings of
the previous clock hour and calls `detect_usage_cycles` (in `energy_analysis.py`).

Energy is **integrated from power**, by the trapezoid rule over consecutive readings:

```
for each pair of consecutive readings in the hour:
    Δt  = time between them, in hours          (a pair more than 1 hour apart is skipped)
    Wh += (power_1 + power_2) / 2 × Δt
total_kwh = Wh / 1000
```

The `energy_kwh` value carried by each reading is stored but **not** used for the hourly
total.

- **Active minutes** are the time in pairs whose average power is 10 W or more.
- **A usage cycle** is counted each time the average rises to 10 W or more after being
  below it.
- **Standby energy** is the energy in pairs averaging between 5 W and 10 W.

Only readings inside the hour are paired. The interval between the last reading of one
hour and the first of the next belongs to neither hour. For 5-minute data that is one
interval in twelve (about 8% of the time); for 30-second data, one in 120 (under 1%).

### 5.2 Daily energy and cost

At 00:15 (Europe/London) `aggregate_daily` sums each device's hourly rows into
`daily_summary` and each home's devices into `home_daily_totals`.

- A "day" is a **UTC calendar day** (`DATE(hour_start)`).
- Cost uses one blended price for the whole day:
  `0.125 × £0.32 (peak) + 0.292 × £0.13 (off-peak) + 0.583 × £0.27 (standard)`
  = **£0.2354 per kWh**. It does not depend on when the energy was used.

Rankings, goals, alerts and personas are all computed from these hourly and daily
tables.

---

## 6. Other generated data

Readings are not the only thing that can be generated.

- **Decisions (responses to alerts).** The admin portal has a "Decision Impact
  Simulator" (`POST /api/admin/decisions/simulate` in `routers/admin.py`). It writes
  random accept, defer and reject responses for synthetic accounts, with random
  response times and random energy savings, and flags each row `is_simulated = 1`.
  **It has never been run on this server**, and no simulator decisions exist in the
  database.
- **Automated test traffic.** `Server Side/scripts/e2e_loop.py` checks the alert loop by
  sending two test alerts to one synthetic account and answering one. Since
  26 Nov 2026 it flags its own answers as `is_simulated = 1`; the answers from earlier
  runs were flagged on that date.
- **Flagged decisions are excluded** from rankings and from persona features, for every
  account.

Decisions on the server at the time of writing: 19 by the real participant, 6 made by
hand in the app on one synthetic account (24 and 25 Nov 2026), and 6 by the automated
test (flagged). The other 48 synthetic accounts have no decisions at all.

---

## 7. Limitations to state in any analysis

**About the synthetic data**

1. **Power values are not physically realistic.** The household scale multiplies the
   wattage, so high-scale homes show appliances drawing far more than a 13 A socket can
   supply (45% of "on" readings exceed 3,000 W; the highest is 32,030 W).
2. **Energy totals are far above the real home's.** A synthetic home with 3 plugs
   averages 18.3 kWh a day; the real home with 6 plugs averages 0.88 kWh. The two
   cannot be compared on absolute energy.
3. **No appliance cycles.** Each 5-minute reading is drawn independently, so durations,
   cycle counts and "active minutes" do not describe real appliance use.
4. **Spikes are injected on purpose.** Between 0.8% and 2.5% of readings are forced
   spikes, including at night. An "unusual usage" alert on a synthetic home is partly
   detecting these.
5. **About 4.6% of the data is missing** in a daily block that moves through the day
   (section 3.8).
6. **Schedules follow UTC, not UK time.** Until the clocks changed on 25 Oct 2026 every
   synthetic household's day was shifted by one hour against UK local time, including
   its "peak avoidance" window.
7. **Not reproducible.** The random numbers are not seeded.
8. **Profiles are assigned by file order,** not by the home's occupants or type.
9. **The data is only as good as the model.** It shows that the pipeline, alerts,
   rankings and dashboards work at the scale of 50 homes. It is not evidence about how
   households behave.

**About the real data**

10. **One home, six appliances,** since 12 Oct 2026. It does not include lighting,
    heating, cooking on a hob, or anything not on a monitored plug.
11. **Values are 30-second samples** of the latest reading, not averages, and voltage
    is assumed to be 230 V.
12. **A plug that drops offline** can leave a repeated value in the data unless the
    Pi runs publisher 1.1.0.

**About the processing**

13. **A small share of energy is not counted** at each hour boundary: about 8% of the
    time for synthetic data, under 1% for real data (section 5.1).
14. **Days are UTC days,** and cost uses one blended price regardless of time of use.

---

## 8. How to check this yourself

On the server (`ssh` in, then `cd /opt/wattwise`):

```bash
# The generator's start-up log: which profile each home received
docker logs wattwise-dummy-sender 2>&1 | grep "persona="

# Its last few cycles (sent / failed)
docker logs --tail 6 wattwise-dummy-sender

# Is the code in the running container the code in the repository?
docker exec wattwise-dummy-sender md5sum /app/dummy_data_sender.py && md5sum dummy_data_sender.py
```

Useful queries (MySQL, database `wattwise_db`):

```sql
-- Readings by account type
SELECT u.is_synthetic, COUNT(*) AS readings, MIN(r.recorded_at), MAX(r.recorded_at)
FROM energy_readings r
JOIN devices d ON d.id = r.device_id
JOIN homes h   ON h.id = d.home_id
JOIN users u   ON u.id = h.user_id
GROUP BY u.is_synthetic;

-- Mean daily energy per home, by generator profile (homes 1 to 50)
SELECT ((home_id - 1) % 15) + 1 AS profile_no, ROUND(AVG(total_kwh), 1) AS mean_kwh_day
FROM home_daily_totals
WHERE home_id <= 50 AND day_date >= CURDATE() - INTERVAL 14 DAY
GROUP BY profile_no ORDER BY profile_no;

-- The real home's readings per device, last 24 hours
SELECT d.name, COUNT(*) AS readings, ROUND(MAX(r.power_watts)) AS max_w
FROM energy_readings r JOIN devices d ON d.id = r.device_id
WHERE d.home_id = 51 AND r.recorded_at >= UTC_TIMESTAMP() - INTERVAL 1 DAY
GROUP BY d.name;
```

To generate one reading locally and see the model at work:

```bash
python -c "
import dummy_data_sender as g, datetime as dt
p = g.HOUSEHOLD_PROFILES[0]                       # profile 1, Eco Champion
t = dt.datetime(2026, 11, 24, 8, 0, tzinfo=dt.timezone.utc)
for _ in range(5): print(g.generate_reading('kettle', t, p, 5))
"
```

---

*Snapshot: code at commit `8908027` and later; server figures measured 29 Nov 2026,
00:25 UTC. The generator code in the running container was confirmed identical to
`dummy_data_sender.py` in the repository.*
