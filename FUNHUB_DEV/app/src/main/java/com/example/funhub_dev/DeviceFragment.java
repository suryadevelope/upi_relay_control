package com.example.funhub_dev;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.viewpager2.adapter.FragmentStateAdapter;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.tabs.TabLayoutMediator;

public class DeviceFragment extends Fragment {
    private static final String ARG_IP = "ip";
    private static final int[] TAB_TITLES = new int[]{
            R.string.tab_overview,
            R.string.tab_cards,
            R.string.tab_wifi,
            R.string.tab_settings,
            R.string.tab_history
    };

    private String ip;
    private MaterialToolbar toolbar;

    public static DeviceFragment newInstance(String ip) {
        DeviceFragment fragment = new DeviceFragment();
        Bundle args = new Bundle();
        args.putString(ARG_IP, ip);
        fragment.setArguments(args);
        return fragment;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ip = requireArguments().getString(ARG_IP, "");
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_device, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        toolbar = view.findViewById(R.id.toolbar);
        toolbar.inflateMenu(R.menu.menu_device);
        toolbar.setNavigationOnClickListener(v ->
                requireActivity().getOnBackPressedDispatcher().onBackPressed());
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_disconnect) {
                ((MainActivity) requireActivity()).disconnectDevice();
                return true;
            }
            return false;
        });

        ViewPager2 pager = view.findViewById(R.id.pager);
        TabLayout tabs = view.findViewById(R.id.tabs);
        pager.setAdapter(new PagerAdapter(requireActivity(), ip));
        pager.setOffscreenPageLimit(1);
        new TabLayoutMediator(tabs, pager, (tab, position) ->
                tab.setText(TAB_TITLES[position])).attach();

        refreshHeader();
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshHeader();
    }

    public void refreshHeader() {
        if (!isAdded() || toolbar == null) {
            return;
        }
        MainActivity activity = (MainActivity) requireActivity();
        DeviceInfo info = activity.state().devices.get(ip);
        String name = info == null || info.name == null ? "Smart Gateway" : info.name;
        toolbar.setTitle(name);
        toolbar.setSubtitle(ip + (info != null && info.online ? "" : " · saved device"));
    }

    private static class PagerAdapter extends FragmentStateAdapter {
        private final String ip;

        PagerAdapter(@NonNull FragmentActivity activity, String ip) {
            super(activity);
            this.ip = ip;
        }

        @NonNull
        @Override
        public Fragment createFragment(int position) {
            switch (position) {
                case 1:
                    return CardsFragment.newInstance(ip);
                case 2:
                    return WifiFragment.newInstance(ip);
                case 3:
                    return SettingsFragment.newInstance(ip);
                case 4:
                    return TransactionsFragment.newInstance(ip);
                case 0:
                default:
                    return OverviewFragment.newInstance(ip);
            }
        }

        @Override
        public int getItemCount() {
            return TAB_TITLES.length;
        }
    }
}
