#!/usr/bin/env python3
import json, sys, tempfile, unittest, wave
from pathlib import Path
import numpy as np
sys.path.insert(0,str(Path(__file__).resolve().parent))
import sola_ab as s

class SolaTests(unittest.TestCase):
    def test_bound_rejects_over_4000(self):
        with self.assertRaises(ValueError): s.sola_search(np.zeros(4100),np.zeros(4001),3400,601)
    def test_zero_search_length_is_single_candidate(self):
        rng=np.random.default_rng(6); ref=rng.normal(size=2400).astype(np.float32)
        self.assertEqual(s.sola_search(ref,ref.copy(),2400,0)[0],0)
    def test_fft_recovers_offsets_zero_37_and_closed_upper_bound(self):
        rng=np.random.default_rng(45); f=3400
        ref=rng.normal(size=f).astype(np.float32)
        for delta in (0,37,480):
            head=np.zeros(f+480,np.float32); head[delta:delta+f]=ref
            got,c,k=s.sola_search(ref,head,f,480)
            self.assertEqual(got,delta); self.assertGreater(c,.999); self.assertEqual(k,'sola')
    def test_silence_and_low_correlation_fallback(self):
        f=2400; ref=np.random.default_rng(2).normal(size=f+480).astype(np.float32)
        self.assertEqual(s.sola_search(ref,np.zeros(f+480),f,480)[2],'silence')
        d,c,k=s.sola_search(ref,np.ones(f+480,np.float32),f,480,corr_floor=.99999)
        self.assertEqual((d,k),(0,'low-correlation'))
    def test_equal_hop_geometry_silence_reset_and_time_conservation(self):
        hop,fade,search=21600,3400,480
        j=s.SolaJoiner(hop,fade,search)
        voiced=np.ones(25600,np.float32)*.1;silence=np.zeros(25600,np.float32)
        outputs=[];kinds=[];tails=[]
        for block in (voiced,silence,voiced,voiced):
            out,kind=j.push(block);outputs.append(out);kinds.append(kind);tails.append(None if j.prev_tail is None else j.prev_tail.copy())
            self.assertEqual(len(out),hop)
        self.assertEqual(kinds,['first','silence','first','sola'])
        self.assertIsNone(tails[1]);self.assertIsNotNone(tails[2])
        self.assertEqual(sum(map(len,outputs)),4*hop)
        self.assertTrue(np.array_equal(tails[0],voiced[hop:hop+fade]))
        self.assertTrue(np.array_equal(tails[3],voiced[hop:hop+fade]))
    def test_psola_explicitly_not_implemented(self):
        with self.assertRaises(NotImplementedError): s.sola_search(np.ones(10),np.ones(10),4,2,psola=True)
    def test_replay_terminal_delta_480_clips_marked_sample_beyond_valid_endpoint(self):
        hop,fade,search=21600,3400,480
        rng=np.random.default_rng(1701)
        # Two gen_ola blocks. The last block's overlap head is an exact copy
        # of the previous raw overlap at candidate S=480; an adversarial 0.8
        # marker is planted at block sample 25,200, outside hop+fade=25,000.
        ref=rng.normal(0,.08,fade).astype(np.float32)
        first=np.zeros(25600,np.float32); first[hop:hop+fade]=ref
        second=rng.normal(0,.04,25600).astype(np.float32)
        second[search:search+fade]=ref
        second[25200]=.8
        with tempfile.TemporaryDirectory() as td:
            src=Path(td)/'gen_ola.f32.wav';out=Path(td)/'out'
            s._wav_write(src,np.concatenate((first,second)))
            args=type('Args',(),{'input':str(src),'out_dir':str(out),'fade_ms':85.0,
                'search_ms':12.0,'corr_floor':.30,'silence_rms':1e-4})()
            flush_targets=[];original_flush=s.SolaJoiner.flush
            def capture_flush(joiner,timeline_end=None):
                flush_targets.append(timeline_end)
                return original_flush(joiner,timeline_end)
            s.SolaJoiner.flush=capture_flush
            try: result=s.run_replay(args)
            finally: s.SolaJoiner.flush=original_flush
            join=json.loads((out/'join_stats.json').read_text())
            params=json.loads((out/'sola_params.json').read_text())
            self.assertEqual(join['boundaries'][-1]['sola_offset'],480,join['boundaries'])
            self.assertEqual(join['boundaries'][-1]['join_kind'],'sola')
            self.assertEqual(params['nominal_timeline_end'],46600)
            self.assertEqual(params['effective_timeline_end'],46120)
            self.assertEqual(params['final_sola_offset'],480)
            self.assertEqual(flush_targets,[46120])
            for name in ('fixed.wav','sola.wav'):
                sr,a=s._wav_read(out/name)
                self.assertEqual(sr,40000);self.assertEqual(len(a),46120)
                self.assertFalse(np.any(np.abs(a[46120:])>0))
                self.assertFalse(np.any(np.isclose(a,0.8,atol=1e-5)))
            self.assertEqual(result['join_stats']['n'],2)

    def test_oracle_self_test_and_fixed_ola_equivalence(self):
        s._self_test()
    def test_complementary_windows_two_presets(self):
        for f in (3400,2400):
            g=s.crossfade_window(f); self.assertLess(float(np.max(np.abs(g+(1-g)-1))),1e-6)
    def test_nonzero_phase_offsets_37_and_250_keep_hop_and_reduce_seam_jump(self):
        hop,fade,search=21600,3400,480
        for offset in (37,250):
            samples=np.arange(hop,dtype=np.float64)
            logical=.18*np.sin(2*np.pi*110*samples/40000)+.07*np.sin(2*np.pi*173*samples/40000+.3)
            ref=logical[:fade].astype(np.float32);continuation=logical[fade:].astype(np.float32)
            pre=np.zeros(hop,np.float32)
            b0=np.zeros(25600,np.float32);b0[:hop]=pre;b0[hop:hop+fade]=ref
            # Place the correct phase at the chosen nonzero offset and a strong
            # distractor at offset zero so fixed overlap produces a visible click.
            b1=np.zeros(25600,np.float32);b1[offset:offset+hop]=np.concatenate((ref,continuation));b1[fade]=.8
            join=s.SolaJoiner(hop,fade,search,corr_floor=.1)
            fixed0=b0[:hop].copy(); fixed1=np.concatenate((s.crossfade(b0[hop:hop+fade],b1[:fade],fade),b1[fade:hop]))
            sola0,_=join.push(b0); sola1,kind=join.push(b1)
            self.assertEqual(len(sola0),hop); self.assertEqual(len(sola1),hop)
            self.assertEqual(join.last_join[0],offset,(offset,join.last_join))
            fixed_global=np.concatenate((fixed0,fixed1));sola_global=np.concatenate((sola0,sola1))
            fixed_final,_=s._postprocess_stream(None,fixed_global,len(fixed_global))
            sola_final,_=s._postprocess_stream(None,sola_global,len(sola_global))
            self.assertEqual(len(fixed_final),len(sola_final))
            # Assess seam windows in final processed waveforms, not raw splice alone.
            # Compare at the body restart, where fixed OLA leaves the shifted
            # source phase uncorrected but SOLA's matched copy meets the body.
            seam=hop+fade
            metrics_fixed=s._seam_window_metrics(fixed_final,[seam],radius_ms=.05)
            metrics_sola=s._seam_window_metrics(sola_final,[seam],radius_ms=.05)
            self.assertLess(metrics_sola['seam_peak_jump'],metrics_fixed['seam_peak_jump'],(offset,metrics_sola,metrics_fixed,kind))
            self.assertLess(metrics_sola['seam_mean_abs_jump'],metrics_fixed['seam_mean_abs_jump'],(offset,metrics_sola,metrics_fixed,kind))
            self.assertGreater(abs(sola_final[-1]),.01)
            self.assertEqual(join.timeline_samples,2*hop)

if __name__=='__main__':unittest.main(verbosity=2)
