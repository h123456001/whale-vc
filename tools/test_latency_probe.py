#!/usr/bin/env python3
import sys, unittest
from pathlib import Path
import numpy as np
sys.path.insert(0,str(Path(__file__).resolve().parent))
import latency_probe as p
from latency_signals import speech_bursts,ess

class LatencyProbeTests(unittest.TestCase):
    def test_speech_burst_rms_calibrated(self):
        x,m=speech_bursts(count=5,gate='warm')
        for b in m['bursts']:
            self.assertGreaterEqual(b['calibrated_rms'],.15)
            self.assertLessEqual(b['calibrated_rms'],.25)
            self.assertGreaterEqual(b['calibrated_rms'],4*.030)
    def test_manifest_phase_coverage_and_gate_gap(self):
        _,warm=speech_bursts(count=8,gate='warm')
        _,cold=speech_bursts(count=8,gate='cold')
        phases=[x['target_block_phase_ms'] for x in warm['bursts']]
        self.assertEqual(phases, sorted(phases))
        self.assertGreaterEqual(min(phases),0); self.assertLessEqual(max(phases),640)
        for m,gap_ms in ((warm,300),(cold,2000)):
            starts=[x['start_sample'] for x in m['bursts']]
            for a,b in zip(starts,starts[1:]): self.assertGreaterEqual((b-a)*1000/48000-200,gap_ms-1)
    def test_stream_delay_known_942ms_with_noise_distortion(self):
        sr=48000; rng=np.random.default_rng(6)
        # Rich deterministic multi-tone/pulsed reference helps envelope correlation.
        t=np.arange(sr*8)/sr
        env=.5+.35*np.sin(2*np.pi*.83*t)+.12*np.sin(2*np.pi*1.91*t)+.05*np.sin(2*np.pi*.37*t)
        ref=(env*(.25*np.sin(2*np.pi*220*t)+.12*np.sin(2*np.pi*733*t))).astype(np.float32)
        distorted=ref*(1+.08*np.tanh(ref*4))+rng.normal(0,.002,len(ref))
        for expected_ms in (942.0,724.5):
            delay=int(round(expected_ms*sr/1000)); rec=np.zeros(len(ref)+delay,np.float32)
            rec[delay:delay+len(ref)]=distorted
            got=p.stream_delay(ref,rec,sr)
            self.assertLessEqual(abs(got['stream_delay_ms']-expected_ms),2.0,got)
    def _run_burst_delay(self,gate,count,delay_ms):
        sr=48000;x,m=speech_bursts(count=count,gate=gate)
        delay=int(round(delay_ms*sr/1000));y=np.zeros(len(x)+delay,np.float32)
        y[delay:delay+len(x)]=x*(1+.025*np.tanh(3*x))
        if gate=='warm':
            # Add plausible low-level 300ms reverberant tails to emulate
            # overlapping previous phrase energy in warm-gate operation.
            tail_n=int(.3*sr)
            for burst in m['bursts']:
                end=delay+burst['end_sample'];n=min(tail_n,len(y)-end)
                if n>0:
                    envelope=np.exp(-np.arange(n)/(0.12*sr)).astype(np.float32)
                    y[end:end+n]+=0.06*envelope*np.sin(2*np.pi*330*np.arange(n)/sr).astype(np.float32)
        return x,y,m
    def test_warm_942ms_all_eight_phases_no_previous_burst_crosstalk(self):
        x,y,m=self._run_burst_delay('warm',8,942.0)
        rows=p.burst_onsets(x,y,48000,m,expected_delay_ms=942.0)
        self.assertEqual(len(rows),8,rows)
        for i,r in enumerate(rows):
            self.assertLessEqual(abs(r['burst_onset_delay_ms']-942.0),2.0,r)
            if i: self.assertGreater(r['search_lo_sample'],rows[i-1]['search_lo_sample'])
            if i+1<len(rows): self.assertLess(r['search_hi_sample'],rows[i+1]['search_hi_sample'])
        self.assertEqual(len(rows),8)
    def test_cold_1350ms_delay_detected(self):
        x,y,m=self._run_burst_delay('cold',4,1350.0)
        rows=p.burst_onsets(x,y,48000,m,expected_delay_ms=1350.0)
        self.assertEqual(len(rows),4,rows)
        for r in rows:self.assertGreater(r['burst_onset_delay_ms'],1200);self.assertLessEqual(abs(r['burst_onset_delay_ms']-1350.0),2.0,r)
    def test_burst_onset_known_delay_and_phase_fields(self):
        sr=48000; x,m=speech_bursts(count=4,gate='warm')
        delay=int(round(31.25*sr/1000)); y=np.zeros(len(x)+delay,np.float32); y[delay:delay+len(x)]=x*(1+.03*np.tanh(3*x))
        rows=p.burst_onsets(x,y,sr,m,expected_delay_ms=31.25)
        self.assertEqual(len(rows),4)
        for r in rows:self.assertLessEqual(abs(r['burst_onset_delay_ms']-31.25),2.0,r)
        result=p.analyze(x,y,sr,m)
        self.assertIn('steady_state_stream_delay_ms',result)
        self.assertIn('burst_onset_delay_ms',result)
        self.assertIn('burst_onset_by_phase',result)
    def test_ess_bypass_known_delay(self):
        sr=48000; x=ess(1.5); delay=round(38.4*sr/1000); y=np.r_[np.zeros(delay,np.float32),x]
        got=p.ess_delay(x,y,sr,max_delay_ms=200)
        self.assertLessEqual(abs(got['ess_delay_ms']-38.4),.2,got)
    def test_report_stats_separately_and_by_phase(self):
        result=p.analyze(np.zeros(100),np.zeros(200),1000,manifest={'bursts':[]})
        self.assertIn('steady_state_stream_delay_ms',result)
        self.assertIn('burst_onset_delay_ms',result)
        self.assertEqual(result['burst_onset_delay_ms']['n'],0)

if __name__=='__main__':unittest.main(verbosity=2)
